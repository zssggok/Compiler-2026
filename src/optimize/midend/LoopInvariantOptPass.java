package optimize.midend;

import midend.llvm.IrBuilder;
import midend.llvm.instr.*;
import midend.llvm.instr.io.GetStringInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrValue;
import optimize.OptUtil;
import optimize.analysis.CfgAnalysis;
import optimize.analysis.DomAnalysis;
import optimize.analysis.LoopAnalysis;
import optimize.analysis.SideEffectAnalysis;

import java.util.*;

//循环不变代码外提（LICM：纯指令、只读/纯调用、不变 Load）与循环标量内存提升（Loop Register Promotion）
public class LoopInvariantOptPass {

    public static boolean runOnFunction(IrFunction function, SideEffectAnalysis sideEffect) {
        if (function.getBasicBlocks().isEmpty()) return false;
        boolean anyChanged = false;
        LoopAnalysis loopAnalysis = new LoopAnalysis(function);
        DomAnalysis dom = loopAnalysis.getDom();
        CfgAnalysis cfg = loopAnalysis.getCfg();

        for (LoopAnalysis.NaturalLoop loop : loopAnalysis.getLoopsInnerFirst()) {
            boolean hoisted = hoistLoopInvariants(loop, function, cfg, dom, sideEffect);
            boolean promoted = promoteLoopMemory(loop, function, cfg, dom, sideEffect);
            if (hoisted || promoted) {
                anyChanged = true;
                if (promoted) {
                    Mem2RegPass.runOnFunction(function);
                    return true;
                }
            }
        }
        return anyChanged;
    }

    /*
    Part1:循环不变代码外提
     */
    private static boolean hoistLoopInvariants(LoopAnalysis.NaturalLoop loop, IrFunction function,
                                               CfgAnalysis cfg, DomAnalysis dom, SideEffectAnalysis sideEffect) {
        List<StoreInstr> loopStores = new ArrayList<>();
        List<CallInstr> loopCalls = new ArrayList<>();
        boolean loopHasGetString = false;
        for (IrBasicBlock bb : loop.getBlocks()) {
            for (Instr instr : bb.getInstrList()) {
                if (instr instanceof StoreInstr st) loopStores.add(st);
                else if (instr instanceof CallInstr call) loopCalls.add(call);
                else if (instr instanceof GetStringInstr) loopHasGetString = true;
            }
        }

        boolean changed = false, iterChanged = true;
        IrBasicBlock preheader = null;
        while (iterChanged) {
            iterChanged = false;
            for (IrBasicBlock bb : cfg.getRpoBlocks()) {
                if (!loop.contains(bb)) continue;
                boolean guaranteedExec = dominatesAllLatches(bb, loop, dom);
                for (Instr instr : new ArrayList<>(bb.getInstrList())) {
                    if (!canHoist(instr, loop, guaranteedExec, loopStores, loopCalls, loopHasGetString, sideEffect)) continue;
                    if (preheader == null) preheader = LoopAnalysis.ensurePreheader(loop, function, cfg);
                    bb.detachInstr(instr);
                    preheader.addInstrBeforeTerminator(instr);
                    iterChanged = true;
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static boolean canHoist(Instr instr, LoopAnalysis.NaturalLoop loop, boolean guaranteedExec,
                                    List<StoreInstr> loopStores, List<CallInstr> loopCalls,
                                    boolean loopHasGetString, SideEffectAnalysis sideEffect) {
        if (instr instanceof PhiInstr || instr.isTerminator() || instr instanceof StoreInstr || instr instanceof AllocateInstr) {
            return false;
        }
        if (instr instanceof AluInstr alu) {
            if (!allOperandsInvariant(alu, loop)) return false;
            if (alu.getAluOp() == AluInstr.AluType.SDIV || alu.getAluOp() == AluInstr.AluType.SREM) {
                Integer r = OptUtil.getConstInt(alu.getValueR());
                return (r != null && r != 0) || guaranteedExec;
            }
            return true;
        }
        if (instr instanceof CompareInstr || instr instanceof GepInstr || instr instanceof ExtendInstr || instr instanceof TruncInstr) {
            return allOperandsInvariant(instr, loop);
        }
        if (instr instanceof CallInstr call && sideEffect != null) {
            if (!guaranteedExec || !allOperandsInvariant(call, loop)) return false;
            SideEffectAnalysis.FuncSummary sum = sideEffect.getSummary(call.getTargetFunction());
            if (!sum.isReadOnly()) return false;
            if (sum.isStrictlyPure()) return true;
            if (loopHasGetString) return false;
            if (sum.readsUnknown || sum.readsPtrParam) {
                if (!loopStores.isEmpty()) {
                    if (sum.readsUnknown) return false;
                    for (IrValue arg : call.getParamList()) {
                        if (arg.getIrType() instanceof IrPointerType) {
                            for (StoreInstr st : loopStores) {
                                if (sideEffect.mayAlias(arg, st.getPointer())) return false;
                            }
                        }
                    }
                }
                for (CallInstr other : loopCalls) {
                    if (other != call && !sideEffect.isReadOnly(other.getTargetFunction())) return false;
                }
            }
            for (IrGlobalValue readGv : sum.readGlobals) {
                for (StoreInstr st : loopStores) { if (sideEffect.mayAlias(readGv, st.getPointer())) return false; }
                for (CallInstr other : loopCalls) { if (other != call && sideEffect.callMayWrite(other, readGv)) return false; }
            }
            return true;
        }
        if (instr instanceof LoadInstr load && sideEffect != null) {
            IrValue ptr = load.getPointer();
            if (!isValueLoopInvariant(ptr, loop) || loopHasGetString) return false;
            if (!(guaranteedExec || ptr instanceof IrGlobalValue || ptr instanceof AllocateInstr)) return false;
            for (StoreInstr st : loopStores) { if (sideEffect.mayAlias(ptr, st.getPointer())) return false; }
            for (CallInstr call : loopCalls) { if (sideEffect.callMayWrite(call, ptr)) return false; }
            return true;
        }
        return false;
    }

    /*
    Part2:循环标量内存提升（Loop Register Promotion）
     */
    private static boolean promoteLoopMemory(LoopAnalysis.NaturalLoop loop, IrFunction function,
                                             CfgAnalysis cfg, DomAnalysis dom, SideEffectAnalysis sideEffect) {
        if (sideEffect == null || loop.getExits().size() != 1) return false;
        IrBasicBlock exitBlock = loop.getExits().get(0);
        for (IrBasicBlock pred : cfg.getPreds(exitBlock)) {
            if (!loop.contains(pred)) return false;
        }

        List<LoadInstr> allLoads = new ArrayList<>();
        List<StoreInstr> allStores = new ArrayList<>();
        List<CallInstr> allCalls = new ArrayList<>();
        for (IrBasicBlock bb : loop.getBlocks()) {
            for (Instr instr : bb.getInstrList()) {
                if (instr instanceof LoadInstr ld) allLoads.add(ld);
                else if (instr instanceof StoreInstr st) allStores.add(st);
                else if (instr instanceof CallInstr call) allCalls.add(call);
                else if (instr instanceof GetStringInstr) return false;
            }
        }
        if (allStores.isEmpty()) return false;

        Set<IrValue> checkedPtrs = new HashSet<>();
        for (StoreInstr candStore : allStores) {
            IrValue ptr = candStore.getPointer();
            if (!checkedPtrs.add(ptr) || !isValueLoopInvariant(ptr, loop)) continue;
            IrType elemType = ((IrPointerType) ptr.getIrType()).getTargetType();
            if (elemType != IrBaseType.INT32 && elemType != IrBaseType.INT8) continue;
            if (!dominatesAllLatches(candStore.getInBasicBlock(), loop, dom) && !(ptr instanceof IrGlobalValue)) continue;
            if (loop.getExitingBlocks().contains(loop.getHeader()) && !(ptr instanceof IrGlobalValue)) continue;

            boolean conflict = false;
            List<StoreInstr> matchedStores = new ArrayList<>();
            List<LoadInstr> matchedLoads = new ArrayList<>();
            for (StoreInstr st : allStores) {
                if (SideEffectAnalysis.mustAlias(st.getPointer(), ptr)) matchedStores.add(st);
                else if (sideEffect.mayAlias(st.getPointer(), ptr)) { conflict = true; break; }
            }
            if (conflict) continue;
            for (LoadInstr ld : allLoads) {
                if (SideEffectAnalysis.mustAlias(ld.getPointer(), ptr)) matchedLoads.add(ld);
                else if (sideEffect.mayAlias(ld.getPointer(), ptr)) { conflict = true; break; }
            }
            if (conflict) continue;
            for (CallInstr call : allCalls) {
                if (!sideEffect.isStrictlyPure(call.getTargetFunction())) { conflict = true; break; }
            }
            if (conflict) continue;

            //通过临时 alloca 完成入口读、循环内读写、出口写回，交由 Mem2Reg 提升为寄存器
            IrBasicBlock preheader = LoopAnalysis.ensurePreheader(loop, function, cfg);
            AllocateInstr tmpAlloc = new AllocateInstr(IrBuilder.nextOptVarName(), elemType);
            function.getBasicBlocks().get(0).addInstrAtHead(tmpAlloc);

            LoadInstr initLoad = new LoadInstr(IrBuilder.nextOptVarName(), ptr);
            preheader.addInstrBeforeTerminator(initLoad);
            preheader.addInstrBeforeTerminator(new StoreInstr(initLoad, tmpAlloc));

            for (LoadInstr ld : matchedLoads) ld.setOperand(0, tmpAlloc);
            for (StoreInstr st : matchedStores) st.setOperand(1, tmpAlloc);

            int pos = 0;
            while (pos < exitBlock.getInstrList().size() && exitBlock.getInstrList().get(pos) instanceof PhiInstr) pos++;
            LoadInstr finalLoad = new LoadInstr(IrBuilder.nextOptVarName(), tmpAlloc);
            exitBlock.addInstrAt(pos, finalLoad);
            exitBlock.addInstrAt(pos + 1, new StoreInstr(finalLoad, ptr));
            return true;
        }
        return false;
    }

    private static boolean allOperandsInvariant(Instr instr, LoopAnalysis.NaturalLoop loop) {
        List<IrValue> ops = (instr instanceof CallInstr call) ? call.getParamList() : instr.getUseValueList();
        for (IrValue op : ops) {
            if (!isValueLoopInvariant(op, loop)) return false;
        }
        return true;
    }

    public static boolean isValueLoopInvariant(IrValue val, LoopAnalysis.NaturalLoop loop) {
        if (val instanceof Instr defInstr) {
            IrBasicBlock defBB = defInstr.getInBasicBlock();
            return defBB == null || !loop.contains(defBB);
        }
        return true;
    }

    private static boolean dominatesAllLatches(IrBasicBlock bb, LoopAnalysis.NaturalLoop loop, DomAnalysis dom) {
        for (IrBasicBlock latch : loop.getLatches()) {
            if (!dom.dominates(bb, latch)) return false;
        }
        return true;
    }
}
