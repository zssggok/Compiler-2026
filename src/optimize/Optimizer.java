package optimize;

import midend.llvm.IrBuilder;
import midend.llvm.IrModule;
import midend.llvm.constant.IrConstantChar;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrValue;
import optimize.analysis.CfgAnalysis;
import optimize.analysis.LoopAnalysis;
import optimize.analysis.SideEffectAnalysis;
import optimize.midend.*;

import java.util.*;

//编译器优化总控流水线（中端 SSA/标量/循环优化 + 静态非负分析 + 退出 SSA + 后端 MIPS 生成）
public class Optimizer {

    public static Map<IrFunction, Set<IrValue>> optimizeIr(IrModule module) {
        /*
        Part1:初步清理与 Mem2Reg 构造 SSA
         */
        if (OptimizeConfig.ENABLE_SIMPLIFY_CFG) {
            //先用SimplifyCfgPass删掉前端的死块
            for (IrFunction f : module.getFunctions()) SimplifyCfgPass.runOnFunction(f);
        }
        for (IrFunction f : module.getFunctions()) {
            //构造SSA
            if (OptimizeConfig.ENABLE_MEM2REG) Mem2RegPass.runOnFunction(f);
            if (OptimizeConfig.ENABLE_SIMPLIFY_CFG) SimplifyCfgPass.runOnFunction(f);
        }

        /*
        Part2:预内联 LICM 与函数内联
         */
        runScalarCleanupRound(module);
        if (OptimizeConfig.ENABLE_LICM || OptimizeConfig.ENABLE_LOOP_MEMORY_PROMOTION) {
           //先跑一次内联
            SideEffectAnalysis preInlineSe = new SideEffectAnalysis(module);
            boolean hoisted = false;
            for (IrFunction f : module.getFunctions()) hoisted |= LoopInvariantOptPass.runOnFunction(f, preInlineSe);
            if (hoisted) runScalarCleanupRound(module);
        }
        if ((OptimizeConfig.ENABLE_FUNC_INLINE || OptimizeConfig.ENABLE_RECURSIVE_INLINE)
                && FunctionInlinePass.run(module)) {
            //再进行函数内联
            if (OptimizeConfig.ENABLE_DEAD_FUNCTION_ELIM) DeadCodeElimPass.removeDeadFunctions(module);
            for (IrFunction f : module.getFunctions()) {
                if (OptimizeConfig.ENABLE_MEM2REG) Mem2RegPass.runOnFunction(f);
                if (OptimizeConfig.ENABLE_SIMPLIFY_CFG) SimplifyCfgPass.runOnFunction(f);
            }
        }

        /*
        Part3:迭代标量优化不动点
         */
        runScalarFixpoint(module, 6);

        /*
        Part4:循环专项优化（旋转 -> GEP规范化 -> LICM/闭合公式/IVSR）
         */
        if (OptimizeConfig.ENABLE_LOOP_ROTATE) {
            for (IrFunction f : module.getFunctions()) {
                if (f.getBasicBlocks().size() <= 2048 && LoopRotatePass.runOnFunction(f)
                        && OptimizeConfig.ENABLE_SIMPLIFY_CFG) SimplifyCfgPass.runOnFunction(f);
            }
            runScalarFixpoint(module, 3);
        }

        for (IrFunction f : module.getFunctions()) {
            if (f.getBasicBlocks().size() <= 2048) {
                if (OptimizeConfig.ENABLE_GLOBAL_BASE_HOIST) hoistGlobalArrayBasesInLoops(f);
                if (OptimizeConfig.ENABLE_LOOP_GEP_CANONICALIZATION) canonicalizeLoopGeps(f);
            }
        }

        Set<IrBasicBlock> guardedLoops = new HashSet<>();
        for (int round = 0; round < 4; round++) {
            boolean changed = false;
            SideEffectAnalysis se = new SideEffectAnalysis(module);
            for (IrFunction f : module.getFunctions()) {
                if (f.getBasicBlocks().size() > 2048) continue;
                if (OptimizeConfig.ENABLE_LICM || OptimizeConfig.ENABLE_LOOP_MEMORY_PROMOTION) {
                    changed |= LoopInvariantOptPass.runOnFunction(f, se);
                }
                if (OptimizeConfig.ENABLE_LOOP_ROTATE && LoopRotatePass.runOnFunction(f)) {
                    if (OptimizeConfig.ENABLE_SIMPLIFY_CFG) SimplifyCfgPass.runOnFunction(f);
                    changed = true;
                }
                if (OptimizeConfig.ENABLE_LOOP_INDUCTION) {
                    changed |= LoopInductionOptPass.runOnFunction(f, se, guardedLoops);
                }
            }
            if (!changed) break;
            if (OptimizeConfig.ENABLE_LOOP_GEP_CANONICALIZATION) {
                for (IrFunction f : module.getFunctions()) {
                    if (f.getBasicBlocks().size() <= 2048) canonicalizeLoopGeps(f);
                }
            }
            runScalarFixpoint(module, 3);
        }

        if (OptimizeConfig.ENABLE_LOOP_CALL_CACHE) {
            SideEffectAnalysis effects = new SideEffectAnalysis(module);
            boolean cached = false;
            for (IrFunction f : module.getFunctions()) cached |= LoopCallCachePass.runOnFunction(f, effects);
            if (cached) runScalarFixpoint(module, 3);
        }
        if (OptimizeConfig.ENABLE_DEAD_FUNCTION_ELIM) DeadCodeElimPass.removeDeadFunctions(module);

        /*
        Part5:静态非负值分析（供后端将非负除/模 2^k 优化为单周期移位/掩码）
         */
        Map<IrFunction, Set<IrValue>> nonNegMap = new HashMap<>();
        if (OptimizeConfig.ENABLE_NON_NEGATIVE_ANALYSIS) {
            for (IrFunction f : module.getFunctions()) nonNegMap.put(f, analyzeNonNegativeValues(f));
        }
        return nonNegMap;
    }

    public static void lowerOutOfSsa(IrModule module) {
        for (IrFunction f : module.getFunctions()) PhiElimPass.runOnFunction(f);
    }

    private static void runScalarFixpoint(IrModule module, int maxRounds) {
        for (int r = 0; r < maxRounds; r++) {
            if (!runScalarCleanupRound(module)) break;
        }
    }

    private static boolean runScalarCleanupRound(IrModule module) {
        boolean changed = false;
        SideEffectAnalysis se = OptimizeConfig.ENABLE_DCE || OptimizeConfig.ENABLE_PURE_CALL_CSE
                ? new SideEffectAnalysis(module) : null;
        for (IrFunction f : module.getFunctions()) {
            if (OptimizeConfig.ENABLE_SIMPLIFY_CFG) changed |= SimplifyCfgPass.runOnFunction(f);
            if (OptimizeConfig.ENABLE_CONST_FOLD) changed |= ConstantFoldPass.runOnFunction(f);
            if (OptimizeConfig.ENABLE_CSE || OptimizeConfig.ENABLE_PURE_CALL_CSE) {
                changed |= CommonSubexpressionPass.runOnFunction(f, OptimizeConfig.ENABLE_PURE_CALL_CSE ? se : null);
            }
            if (OptimizeConfig.ENABLE_LOAD_FORWARDING || OptimizeConfig.ENABLE_DISJOINT_STORE_FORWARDING) {
                changed |= LocalLoadForwardPass.runOnFunction(f);
            }
            if (OptimizeConfig.ENABLE_DCE) changed |= DeadCodeElimPass.runOnFunction(f, se);
            if (OptimizeConfig.ENABLE_SIMPLIFY_CFG) changed |= SimplifyCfgPass.runOnFunction(f);
        }
        return changed;
    }

    /*
    Part6:GEP 地址规范化与全局数组基址外提
     */
    private static void hoistGlobalArrayBasesInLoops(IrFunction func) {
        if (func.getBasicBlocks().isEmpty()) return;
        LoopAnalysis loopAnalysis = new LoopAnalysis(func);
        CfgAnalysis cfg = loopAnalysis.getCfg();
        for (LoopAnalysis.NaturalLoop loop : loopAnalysis.getLoopsInnerFirst()) {
            Map<IrGlobalValue, GepInstr> baseCache = new HashMap<>();
            IrBasicBlock preheader = null;
            for (IrBasicBlock bb : new ArrayList<>(loop.getBlocks())) {
                for (Instr instr : new ArrayList<>(bb.getInstrList())) {
                    if (!(instr instanceof GepInstr gep) || !(gep.getPointer() instanceof IrGlobalValue gv)) continue;
                    if (gep.getOffset() instanceof IrConstantInt ci && ci.getValue() == 0) continue;
                    GepInstr basePtr = baseCache.get(gv);
                    if (basePtr == null) {
                        if (preheader == null) preheader = LoopAnalysis.ensurePreheader(loop, func, cfg);
                        basePtr = new GepInstr(IrBuilder.nextOptVarName(), gv, new IrConstantInt(0));
                        preheader.addInstrBeforeTerminator(basePtr);
                        baseCache.put(gv, basePtr);
                    }
                    gep.setOperand(0, basePtr);
                }
            }
        }
    }

    private static void canonicalizeLoopGeps(IrFunction func) {
        if (func.getBasicBlocks().isEmpty()) return;
        LoopAnalysis loopAnalysis = new LoopAnalysis(func);
        for (LoopAnalysis.NaturalLoop loop : loopAnalysis.getLoopsInnerFirst()) {
            for (int iter = 0; iter < 4; iter++) {
                boolean changed = false;
                for (IrBasicBlock bb : new ArrayList<>(loop.getBlocks())) {
                    for (Instr instr : new ArrayList<>(bb.getInstrList())) {
                        if (!(instr instanceof GepInstr gep) || !LoopInvariantOptPass.isValueLoopInvariant(gep.getPointer(), loop)) continue;
                        if (!(gep.getOffset() instanceof AluInstr add) || add.getAluOp() != AluInstr.AluType.ADD) continue;
                        boolean lInv = LoopInvariantOptPass.isValueLoopInvariant(add.getValueL(), loop);
                        boolean rInv = LoopInvariantOptPass.isValueLoopInvariant(add.getValueR(), loop);
                        if (lInv == rInv) continue;
                        IrValue invPart = lInv ? add.getValueL() : add.getValueR();
                        IrValue varPart = lInv ? add.getValueR() : add.getValueL();
                        int idx = bb.getInstrList().indexOf(gep);
                        if (idx >= 0) {
                            GepInstr baseGep = new GepInstr(IrBuilder.nextOptVarName(), gep.getPointer(), invPart);
                            GepInstr elemGep = new GepInstr(IrBuilder.nextOptVarName(), baseGep, varPart);
                            bb.addInstrAt(idx, baseGep);
                            bb.addInstrAt(idx + 1, elemGep);
                            gep.replaceAllUsesWith(elemGep);
                            gep.eraseFromParent();
                            changed = true;
                        }
                    }
                }
                if (!changed) break;
            }
        }
    }

    /*
    Part7:静态非负值分析
     */
    private static Set<IrValue> analyzeNonNegativeValues(IrFunction func) {
        Set<IrValue> nonNeg = new HashSet<>();
        if (func.getBasicBlocks().isEmpty() || func.getBasicBlocks().size() > 2048) return nonNeg;

        LoopAnalysis loopAnalysis = new LoopAnalysis(func);
        CfgAnalysis cfg = loopAnalysis.getCfg();
        Set<PhiInstr> boundedNonNegIvs = new HashSet<>();
        for (LoopAnalysis.NaturalLoop loop : loopAnalysis.getLoopsInnerFirst()) {
            LoopInductionOptPass.CountingLoopInfo info = LoopInductionOptPass.matchSingleBlockCountingLoop(loop, cfg);
            if (info != null && info.iv.step > 0
                    && (info.continueOp == CompareInstr.CompareOp.SLT || info.continueOp == CompareInstr.CompareOp.SLE)) {
                Integer cInit = OptUtil.getConstInt(info.iv.init);
                if (cInit != null && cInit >= 0) boundedNonNegIvs.add(info.iv.phi);
            }
            if (loop.getLatches().size() == 1) {
                IrBasicBlock preheader = loop.getPreheader(cfg);
                if (preheader != null) {
                    for (LoopInductionOptPass.BasicIV iv : LoopInductionOptPass.findBasicIVs(loop, preheader, loop.getLatches().get(0))) {
                        Integer cInit = OptUtil.getConstInt(iv.init);
                        if (cInit != null && cInit >= 0 && iv.step > 0 && isBoundedAboveInLoop(iv, loop)) {
                            boundedNonNegIvs.add(iv.phi);
                        }
                    }
                }
            }
        }

        boolean changed = true;
        while (changed) {
            changed = false;
            for (IrBasicBlock bb : func.getBasicBlocks()) {
                for (Instr instr : bb.getInstrList()) {
                    if (nonNeg.contains(instr)) continue;
                    boolean isNN = false;
                    if (instr instanceof ExtendInstr || instr instanceof CompareInstr) {
                        isNN = true;
                    } else if (instr instanceof PhiInstr phi) {
                        if (boundedNonNegIvs.contains(phi)) {
                            isNN = true;
                        } else if (phi.getIncomingCount() > 0) {
                            isNN = true;
                            for (int i = 0; i < phi.getIncomingCount(); i++) {
                                IrValue v = phi.getIncomingValue(i);
                                if (v != phi && !isKnownNonNeg(v, nonNeg)) { isNN = false; break; }
                            }
                        }
                    } else if (instr instanceof AluInstr alu) {
                        AluInstr.AluType op = alu.getAluOp();
                        IrValue l = alu.getValueL(), r = alu.getValueR();
                        if (op == AluInstr.AluType.AND) isNN = isKnownNonNeg(l, nonNeg) || isKnownNonNeg(r, nonNeg);
                        else if (op == AluInstr.AluType.OR) isNN = isKnownNonNeg(l, nonNeg) && isKnownNonNeg(r, nonNeg);
                        else if (op == AluInstr.AluType.LSHR) {
                            Integer sh = OptUtil.getConstInt(r);
                            isNN = (sh != null && (sh & 31) > 0) || isKnownNonNeg(l, nonNeg);
                        } else if (op == AluInstr.AluType.ASHR) isNN = isKnownNonNeg(l, nonNeg);
                        else if (op == AluInstr.AluType.SDIV || op == AluInstr.AluType.SREM) {
                            Integer cr = OptUtil.getConstInt(r);
                            isNN = isKnownNonNeg(l, nonNeg) && cr != null && cr > 0;
                        }
                    }
                    if (isNN) { nonNeg.add(instr); changed = true; }
                }
            }
        }
        return nonNeg;
    }

    private static boolean isKnownNonNeg(IrValue v, Set<IrValue> nonNeg) {
        if (v instanceof IrConstantInt ci) return ci.getValue() >= 0;
        if (v instanceof IrConstantChar) return true;
        return nonNeg.contains(v);
    }

    private static boolean isBoundedAboveInLoop(LoopInductionOptPass.BasicIV iv, LoopAnalysis.NaturalLoop loop) {
        for (IrBasicBlock exiting : loop.getExitingBlocks()) {
            if (exiting.getTerminator() instanceof BranchInstr br && br.getCondition() instanceof CompareInstr cmp) {
                boolean trueIn = loop.contains(br.getTrueBlock()), falseIn = loop.contains(br.getFalseBlock());
                if (trueIn == falseIn) continue;
                CompareInstr.CompareOp contOp = trueIn ? cmp.getCompareOp() : OptUtil.invertCompareOp(cmp.getCompareOp());
                if ((cmp.getValueL() == iv.phi || cmp.getValueL() == iv.stepInstr)
                        && (contOp == CompareInstr.CompareOp.SLT || contOp == CompareInstr.CompareOp.SLE)) return true;
                if ((cmp.getValueR() == iv.phi || cmp.getValueR() == iv.stepInstr)
                        && (contOp == CompareInstr.CompareOp.SGT || contOp == CompareInstr.CompareOp.SGE)) return true;
            }
        }
        return false;
    }
}
