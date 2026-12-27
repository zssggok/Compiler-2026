package optimize.backend;

import backend.mips.MipsBuilder;
import backend.mips.MipsModule;
import backend.mips.Register;
import backend.mips.assembly.*;
import backend.mips.assembly.fake.MarsLa;
import backend.mips.assembly.fake.MarsLi;
import backend.mips.assembly.fake.MarsMove;
import midend.llvm.IrModule;
import midend.llvm.constant.IrConstantString;
import midend.llvm.instr.*;
import midend.llvm.instr.io.*;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.use.IrUse;
import midend.llvm.use.IrUser;
import midend.llvm.value.*;
import optimize.OptUtil;
import optimize.OptimizeConfig;
import optimize.analysis.CfgAnalysis;
import optimize.analysis.LivenessAnalysis;

import java.util.*;
import java.util.function.BiFunction;

//优化版 MIPS 代码生成：图着色寄存器分配、高效调用约定、Shrink-Wrapping、尾调用与分支/地址融合
public class OptMipsGenerator {

    private static final Register SCRATCH1 = Register.T8;
    private static final Register SCRATCH2 = Register.T9;
    private static final Register[] ARG_REGS = {Register.A0, Register.A1, Register.A2, Register.A3};

    private static class FuncContext {
        AluInstr lastHardwareDivide;
        final IrFunction function;
        final GraphColorAllocator.AllocationResult alloc;
        final Set<IrValue> nonNegativeValues;
        final Set<CompareInstr> fusedCompares = new HashSet<>();
        final Map<GepInstr, FoldedAddr> foldedGeps = new HashMap<>();
        final Map<AllocateInstr, Integer> allocaOffsets = new HashMap<>();
        final Map<IrValue, Integer> spillOffsets = new HashMap<>();
        int frameSize, raOffset, calleeSaveBase, callerSaveBase;

        FuncContext(IrFunction function, GraphColorAllocator.AllocationResult alloc, Set<IrValue> nonNegativeValues) {
            this.function = function; this.alloc = alloc; this.nonNegativeValues = nonNegativeValues;
        }
    }

    private static class FoldedAddr {
        final IrValue base;
        final int byteOffset;
        FoldedAddr(IrValue base, int byteOffset) { this.base = base; this.byteOffset = byteOffset; }
    }

    public static MipsModule generate(IrModule module, Map<IrFunction, Set<IrValue>> nonNegMap) {
        MipsBuilder.init();
        module.generateDataMips();
        new MipsJump(MipsJump.JumpType.JAL, "main");
        new MipsJump(MipsJump.JumpType.J, "__program_exit");

        for (IrFunction func : module.getFunctions()) {
            Set<IrValue> nonNeg = nonNegMap != null ? nonNegMap.getOrDefault(func, Collections.emptySet()) : Collections.emptySet();
            generateFunction(func, nonNeg);
        }

        new MipsLabel("__program_exit");
        new MarsLi(Register.V0, 10);
        new MipsSyscall();

        return MipsBuilder.getCurrentModule();
    }

    /*
    Part1:函数级代码生成、Shrink-Wrapping、尾调用与栈帧布局
     */
    private static void generateFunction(IrFunction func, Set<IrValue> nonNeg) {
        if (func.getBasicBlocks().isEmpty()) return;

        Set<CompareInstr> fusedCompares = OptimizeConfig.ENABLE_COMPARE_BRANCH_FUSION
                ? findFusedCompares(func) : Set.of();
        Map<GepInstr, FoldedAddr> foldedGeps = OptimizeConfig.ENABLE_ADDRESS_FOLDING
                ? findFoldedGeps(func) : Map.of();
        Set<Instr> allFolded = new HashSet<>(fusedCompares);
        allFolded.addAll(foldedGeps.keySet());

        GraphColorAllocator.AllocationResult alloc = OptimizeConfig.ENABLE_REG_ALLOC
                ? GraphColorAllocator.allocate(func, allFolded)
                : fallbackAllSpill(func);

        FuncContext ctx = new FuncContext(func, alloc, nonNeg);
        ctx.fusedCompares.addAll(fusedCompares);
        ctx.foldedGeps.putAll(foldedGeps);
        layoutStackFrame(ctx);

        new MipsLabel(func.getMipsLabel());
        Set<IrBasicBlock> emittedEarly = OptimizeConfig.ENABLE_SHRINK_WRAPPING
                ? tryEmitEarlyReturnFastPath(ctx) : Set.of();
        emitPrologue(ctx);

        List<IrBasicBlock> blocks = func.getBasicBlocks();
        for (int i = 0; i < blocks.size(); i++) {
            IrBasicBlock bb = blocks.get(i);
            if (emittedEarly.contains(bb)) continue;

            IrBasicBlock nextBB = null;
            if (OptimizeConfig.ENABLE_FALLTHROUGH) {
                for (int j = i + 1; j < blocks.size(); j++) {
                    if (!emittedEarly.contains(blocks.get(j))) { nextBB = blocks.get(j); break; }
                }
            }
            new MipsLabel(bb.getMipsLabel());
            ctx.lastHardwareDivide = null;

            List<Instr> instrs = bb.getInstrList();
            for (int k = 0; k < instrs.size(); k++) {
                Instr instr = instrs.get(k);
                if (ctx.fusedCompares.contains(instr) || ctx.foldedGeps.containsKey(instr)) continue;
                if (OptimizeConfig.ENABLE_TAIL_CALLS && instr instanceof CallInstr call && k + 1 == instrs.size() - 1
                        && instrs.get(k + 1) instanceof ReturnInstr ret && isTailCallEligible(call, ret, ctx)) {
                    emitTailCall(call, ctx);
                    break;
                }
                emitInstr(instr, nextBB, ctx);
            }
        }
    }

    //收缩包装：递归基准返回在建栈帧前直接用 $a0-$a3 判断并 jr $ra
    private static Set<IrBasicBlock> tryEmitEarlyReturnFastPath(FuncContext ctx) {
        if (ctx.frameSize == 0 || ctx.function.isMainFunction()) return Collections.emptySet();
        List<IrBasicBlock> blocks = ctx.function.getBasicBlocks();
        if (blocks.size() < 3) return Collections.emptySet();
        IrBasicBlock entry = blocks.get(0);
        CfgAnalysis cfg = new CfgAnalysis(ctx.function);
        if (!cfg.getPreds(entry).isEmpty()) return Collections.emptySet();

        List<Instr> entryInstrs = entry.getInstrList();
        if (entryInstrs.size() != 2 || !(entryInstrs.get(0) instanceof CompareInstr cmp)
                || !(entryInstrs.get(1) instanceof BranchInstr br) || br.getCondition() != cmp
                || cmp.getUseList().size() != 1) {
            return Collections.emptySet();
        }
        if (!isEntryArgOrConst(cmp.getValueL(), ctx.function) || !isEntryArgOrConst(cmp.getValueR(), ctx.function)) {
            return Collections.emptySet();
        }

        IrBasicBlock trueB = br.getTrueBlock(), falseB = br.getFalseBlock();
        if (trueB == falseB) return Collections.emptySet();

        IrBasicBlock fastRetBB, slowBB;
        boolean fastOnTrue;
        if (isSimpleFastReturnBlock(trueB, entry, cfg, ctx.function)) {
            fastRetBB = trueB; slowBB = falseB; fastOnTrue = true;
        } else if (isSimpleFastReturnBlock(falseB, entry, cfg, ctx.function)) {
            fastRetBB = falseB; slowBB = trueB; fastOnTrue = false;
        } else {
            return Collections.emptySet();
        }

        String prologueLabel = MipsBuilder.nextInternalLabel();
        CompareInstr.CompareOp goSlowOp = fastOnTrue ? OptUtil.invertCompareOp(cmp.getCompareOp()) : cmp.getCompareOp();
        emitCompareBranch(goSlowOp, cmp.getValueL(), cmp.getValueR(), prologueLabel,
                (v, s) -> getEntryArgReg(v, s, ctx.function));

        ReturnInstr ret = (ReturnInstr) fastRetBB.getInstrList().get(0);
        if (ret.getReturnValue() != null) loadEntryArgOrConst(ret.getReturnValue(), Register.V0, ctx.function);
        new MipsJump(MipsJump.JumpType.JR, Register.RA);
        new MipsLabel(prologueLabel);

        if (blocks.indexOf(slowBB) != 1) { blocks.remove(slowBB); blocks.add(1, slowBB); }
        return Set.of(entry, fastRetBB);
    }

    private static boolean isSimpleFastReturnBlock(IrBasicBlock bb, IrBasicBlock entry, CfgAnalysis cfg, IrFunction func) {
        List<IrBasicBlock> preds = cfg.getPreds(bb);
        if (preds.size() != 1 || preds.get(0) != entry) return false;
        if (bb.getInstrList().size() != 1 || !(bb.getInstrList().get(0) instanceof ReturnInstr ret)) return false;
        return ret.getReturnValue() == null || isEntryArgOrConst(ret.getReturnValue(), func);
    }

    private static boolean isEntryArgOrConst(IrValue val, IrFunction func) {
        if (OptUtil.getConstInt(val) != null) return true;
        if (val instanceof IrParameter p) { int idx = func.getParameterList().indexOf(p); return idx >= 0 && idx < 4; }
        return false;
    }

    private static Register getEntryArgReg(IrValue val, Register scratch, IrFunction func) {
        Integer ci = OptUtil.getConstInt(val);
        if (ci != null) {
            if (ci == 0) return Register.ZERO;
            new MarsLi(scratch, ci);
            return scratch;
        }
        return ARG_REGS[func.getParameterList().indexOf(val)];
    }

    private static void loadEntryArgOrConst(IrValue val, Register target, IrFunction func) {
        Integer ci = OptUtil.getConstInt(val);
        if (ci != null) {
            if (ci == 0) new MarsMove(target, Register.ZERO);
            else new MarsLi(target, ci);
        } else {
            new MarsMove(target, ARG_REGS[func.getParameterList().indexOf(val)]);
        }
    }

    private static boolean isTailCallEligible(CallInstr call, ReturnInstr ret, FuncContext ctx) {
        if (call.getParamList().size() > 4 || !ctx.allocaOffsets.isEmpty()) return false;
        if (ctx.function.getReturnType() == IrBaseType.VOID) return ret.getReturnValue() == null;
        return ret.getReturnValue() == call && call.getUseList().size() == 1;
    }

    private static void emitTailCall(CallInstr call, FuncContext ctx) {
        List<IrValue> params = call.getParamList();
        for (int i = 0; i < params.size(); i++) loadValueInto(params.get(i), ARG_REGS[i], ctx);
        emitFrameTeardown(ctx);
        new MipsJump(MipsJump.JumpType.J, call.getTargetFunction().getMipsLabel());
    }

    private static void layoutStackFrame(FuncContext ctx) {
        int maxOutArgs = 0, maxCallerSave = 0;
        List<AllocateInstr> allocas = new ArrayList<>();
        for (IrBasicBlock bb : ctx.function.getBasicBlocks()) {
            for (Instr instr : bb.getInstrList()) {
                if (instr instanceof AllocateInstr alloc) allocas.add(alloc);
                else if (instr instanceof CallInstr call) {
                    maxOutArgs = Math.max(maxOutArgs, Math.max(0, call.getParamList().size() - 4));
                    List<Register> saves = ctx.alloc.callerSaveAtCall.get(call);
                    if (saves != null) maxCallerSave = Math.max(maxCallerSave, saves.size());
                }
            }
        }

        int offset = maxOutArgs * 4;
        ctx.callerSaveBase = offset;
        offset += maxCallerSave * 4;

        for (AllocateInstr alloc : allocas) {
            ctx.allocaOffsets.put(alloc, offset);
            offset += (MipsBuilder.getTypeSize(alloc.getTargetType()) + 3) & ~3;
        }

        Set<IrValue> stackSpilledParams = new HashSet<>();
        List<IrParameter> params = ctx.function.getParameterList();
        for (int i = 4; i < params.size(); i++) {
            if (ctx.alloc.spilled.contains(params.get(i))) stackSpilledParams.add(params.get(i));
        }
        for (IrValue sp : ctx.alloc.spilled) {
            if (!stackSpilledParams.contains(sp)) { ctx.spillOffsets.put(sp, offset); offset += 4; }
        }

        ctx.calleeSaveBase = offset;
        offset += ctx.alloc.usedCalleeSaved.size() * 4;
        if (ctx.alloc.hasCall) { ctx.raOffset = offset; offset += 4; }
        else ctx.raOffset = -1;

        ctx.frameSize = (offset + 3) & ~3;
        for (int i = 4; i < params.size(); i++) {
            if (stackSpilledParams.contains(params.get(i))) ctx.spillOffsets.put(params.get(i), ctx.frameSize + (i - 4) * 4);
        }
    }

    private static void emitPrologue(FuncContext ctx) {
        if (ctx.frameSize > 0) emitAddiuSp(-ctx.frameSize);
        if (ctx.alloc.hasCall) emitStoreSp(Register.RA, ctx.raOffset);
        for (int i = 0; i < ctx.alloc.usedCalleeSaved.size(); i++) {
            emitStoreSp(ctx.alloc.usedCalleeSaved.get(i), ctx.calleeSaveBase + i * 4);
        }

        List<IrParameter> params = ctx.function.getParameterList();
        for (int i = 0; i < params.size(); i++) {
            IrParameter param = params.get(i);
            Register targetReg = ctx.alloc.regMap.get(param);
            if (i < 4) {
                if (targetReg != null) new MarsMove(targetReg, ARG_REGS[i]);
                else if (ctx.spillOffsets.containsKey(param)) emitStoreSp(ARG_REGS[i], ctx.spillOffsets.get(param));
            } else if (targetReg != null) {
                emitLoadSp(targetReg, ctx.frameSize + (i - 4) * 4);
            }
        }
    }

    private static void emitFrameTeardown(FuncContext ctx) {
        for (int i = 0; i < ctx.alloc.usedCalleeSaved.size(); i++) {
            emitLoadSp(ctx.alloc.usedCalleeSaved.get(i), ctx.calleeSaveBase + i * 4);
        }
        if (ctx.alloc.hasCall) emitLoadSp(Register.RA, ctx.raOffset);
        if (ctx.frameSize > 0) emitAddiuSp(ctx.frameSize);
    }

    /*
    Part2:指令翻译（ALU / Compare / Branch / Load / Store / GEP / Call / IO）
     */
    private static void emitInstr(Instr instr, IrBasicBlock nextBB, FuncContext ctx) {
        // Calls and multiply can clobber HI/LO; a move can redefine an SSA-destruction operand.
        if (instr instanceof CallInstr || instr instanceof IoInstr || instr instanceof MoveInstr
                || instr instanceof GepInstr) {
            ctx.lastHardwareDivide = null;
        }
        if (instr instanceof AluInstr alu) emitAlu(alu, ctx);
        else if (instr instanceof CompareInstr cmp) emitCompare(cmp, ctx);
        else if (instr instanceof BranchInstr br) emitBranch(br, nextBB, ctx);
        else if (instr instanceof JumpInstr jump) {
            if (jump.getTargetBlock() != nextBB) new MipsJump(MipsJump.JumpType.J, jump.getTargetBlock().getMipsLabel());
        } else if (instr instanceof ReturnInstr ret) {
            if (ret.getReturnValue() != null) loadValueInto(ret.getReturnValue(), Register.V0, ctx);
            emitFrameTeardown(ctx);
            new MipsJump(MipsJump.JumpType.JR, Register.RA);
        } else if (instr instanceof LoadInstr load) emitLoad(load, ctx);
        else if (instr instanceof StoreInstr store) emitStore(store, ctx);
        else if (instr instanceof GepInstr gep) emitGep(gep, ctx);
        else if (instr instanceof AllocateInstr alloc) {
            Register dst = ctx.alloc.regMap.get(alloc);
            Integer spillOff = ctx.spillOffsets.get(alloc);
            if (dst != null || spillOff != null) {
                Register target = dst != null ? dst : SCRATCH1;
                emitSpAddr(target, ctx.allocaOffsets.get(alloc));
                if (dst == null) emitStoreSp(target, spillOff);
            }
        } else if (instr instanceof ExtendInstr ext) {
            Register dst = getDstRegOrScratch(ext, SCRATCH1, ctx);
            loadValueInto(ext.getOriginValue(), dst, ctx);
            storeIfSpilled(ext, dst, ctx);
        } else if (instr instanceof TruncInstr trunc) {
            Register dst = getDstRegOrScratch(trunc, SCRATCH1, ctx);
            Register src = ensureInReg(trunc.getOriginValue(), SCRATCH1, ctx);
            new MipsAlu(MipsAlu.AluType.ANDI, dst, src, trunc.getIrType() == IrBaseType.INT1 ? 1 : 255);
            storeIfSpilled(trunc, dst, ctx);
        } else if (instr instanceof MoveInstr move) emitMove(move, ctx);
        else if (instr instanceof CallInstr call) emitCall(call, ctx);
        else if (instr instanceof GetIntInstr gi) {
            new MarsLi(Register.V0, 5); new MipsSyscall(); writeResultFromReg(gi, Register.V0, ctx);
        } else if (instr instanceof GetCharInstr gc) {
            new MarsLi(Register.V0, 12); new MipsSyscall();
            new MipsAlu(MipsAlu.AluType.ANDI, Register.V0, Register.V0, 255);
            writeResultFromReg(gc, Register.V0, ctx);
        } else if (instr instanceof GetStringInstr gs) {
            loadValueInto(gs.getBuffer(), Register.A0, ctx);
            loadValueInto(gs.getMaxLen(), Register.A1, ctx);
            new MarsLi(Register.V0, 8);
            new MipsSyscall();
        } else if (instr instanceof PrintIntInstr pi) {
            loadValueInto(pi.getPrintValue(), Register.A0, ctx); new MarsLi(Register.V0, 1); new MipsSyscall();
        } else if (instr instanceof PrintCharInstr pc) {
            loadValueInto(pc.getPrintValue(), Register.A0, ctx); new MarsLi(Register.V0, 11); new MipsSyscall();
        } else if (instr instanceof PrintStringInstr ps) {
            loadValueInto(ps.getPrintValue(), Register.A0, ctx); new MarsLi(Register.V0, 4); new MipsSyscall();
        }
    }

    private static void emitMove(MoveInstr move, FuncContext ctx) {
        IrValue dstVal = move.getDst(), srcVal = move.getSrc();
        Register dstReg = ctx.alloc.regMap.get(dstVal);
        Integer dstSpill = ctx.spillOffsets.get(dstVal);
        if (dstReg == null && dstSpill == null) return;
        if (dstReg != null) {
            Register srcReg = ctx.alloc.regMap.get(srcVal);
            if (srcReg != null) { if (srcReg != dstReg) new MarsMove(dstReg, srcReg); }
            else loadValueInto(srcVal, dstReg, ctx);
        } else {
            emitStoreSp(ensureInReg(srcVal, SCRATCH1, ctx), dstSpill);
        }
    }

    private static void emitAlu(AluInstr alu, FuncContext ctx) {
        if (!hasStorage(alu, ctx)) return;
        Register dst = getDstRegOrScratch(alu, SCRATCH1, ctx);
        IrValue valL = alu.getValueL(), valR = alu.getValueR();
        Integer cL = OptUtil.getConstInt(valL), cR = OptUtil.getConstInt(valR);
        AluInstr.AluType op = alu.getAluOp();
        if (op == AluInstr.AluType.MUL) ctx.lastHardwareDivide = null;

        //1. 常量乘/除/取模强度削弱
        if (OptimizeConfig.ENABLE_DIV_MUL_OPT) {
            if (op == AluInstr.AluType.MUL && (cR != null || cL != null)) {
                Register src = ensureInReg(cR != null ? valL : valR, Register.V0, ctx);
                DivMulStrengthReduce.emitMulConst(dst, src, cR != null ? cR : cL, SCRATCH1, SCRATCH2);
                storeIfSpilled(alu, dst, ctx);
                return;
            }
            if ((op == AluInstr.AluType.SDIV || op == AluInstr.AluType.SREM) && cR != null && cR != 0) {
                ctx.lastHardwareDivide = null;
                Register src = ensureInReg(valL, Register.V0, ctx);
                boolean nonNeg = ctx.nonNegativeValues.contains(valL);
                if (op == AluInstr.AluType.SDIV) DivMulStrengthReduce.emitSignedDivConst(dst, src, cR, nonNeg, SCRATCH1, SCRATCH2);
                else DivMulStrengthReduce.emitSignedRemConst(dst, src, cR, nonNeg, SCRATCH1, SCRATCH2);
                storeIfSpilled(alu, dst, ctx);
                return;
            }
        }

        if (op == AluInstr.AluType.SDIV || op == AluInstr.AluType.SREM) {
            AluInstr previous = ctx.lastHardwareDivide;
            if (!OptimizeConfig.ENABLE_DIV_REM_REUSE || previous == null
                    || !OptUtil.sameValue(previous.getValueL(), valL)
                    || !OptUtil.sameValue(previous.getValueR(), valR)) {
                Register dividend = ensureInReg(valL, SCRATCH1, ctx);
                Register divisor = ensureInReg(valR, SCRATCH2, ctx);
                new MipsMdu(MipsMdu.MduType.DIV, dividend, divisor);
                ctx.lastHardwareDivide = alu;
            }
            new MipsMdu(op == AluInstr.AluType.SDIV ? MipsMdu.MduType.MFLO : MipsMdu.MduType.MFHI, dst);
            storeIfSpilled(alu, dst, ctx);
            return;
        }

        //2. 立即数指令选择
        if (OptimizeConfig.ENABLE_IMMEDIATE_SELECTION && op == AluInstr.AluType.ADD
                && (cR != null && OptUtil.isSigned16(cR) || cL != null && OptUtil.isSigned16(cL))) {
            boolean rightConst = cR != null && OptUtil.isSigned16(cR);
            new MipsAlu(MipsAlu.AluType.ADDIU, dst, ensureInReg(rightConst ? valL : valR, SCRATCH1, ctx), rightConst ? cR : cL);
            storeIfSpilled(alu, dst, ctx);
            return;
        }
        if (OptimizeConfig.ENABLE_IMMEDIATE_SELECTION && op == AluInstr.AluType.SUB) {
            if (cR != null && cR != Integer.MIN_VALUE && OptUtil.isSigned16(-cR)) {
                new MipsAlu(MipsAlu.AluType.ADDIU, dst, ensureInReg(valL, SCRATCH1, ctx), -cR);
                storeIfSpilled(alu, dst, ctx);
                return;
            }
            if (cL != null && cL == 0) {
                new MipsAlu(MipsAlu.AluType.SUBU, dst, Register.ZERO, ensureInReg(valR, SCRATCH1, ctx));
                storeIfSpilled(alu, dst, ctx);
                return;
            }
        }
        if (OptimizeConfig.ENABLE_IMMEDIATE_SELECTION
                && (op == AluInstr.AluType.AND || op == AluInstr.AluType.OR || op == AluInstr.AluType.XOR)
                && cR != null && OptUtil.isUnsigned16(cR)) {
            MipsAlu.AluType immOp = op == AluInstr.AluType.AND ? MipsAlu.AluType.ANDI
                    : (op == AluInstr.AluType.OR ? MipsAlu.AluType.ORI : MipsAlu.AluType.XORI);
            new MipsAlu(immOp, dst, ensureInReg(valL, SCRATCH1, ctx), cR);
            storeIfSpilled(alu, dst, ctx);
            return;
        }
        if (OptimizeConfig.ENABLE_IMMEDIATE_SELECTION
                && (op == AluInstr.AluType.SHL || op == AluInstr.AluType.LSHR || op == AluInstr.AluType.ASHR)
                && cR != null) {
            MipsAlu.AluType shOp = op == AluInstr.AluType.SHL ? MipsAlu.AluType.SLL
                    : (op == AluInstr.AluType.LSHR ? MipsAlu.AluType.SRL : MipsAlu.AluType.SRA);
            new MipsAlu(shOp, dst, ensureInReg(valL, SCRATCH1, ctx), cR & 31);
            storeIfSpilled(alu, dst, ctx);
            return;
        }

        //3. 通用寄存器-寄存器 ALU
        Register rL = ensureInReg(valL, SCRATCH1, ctx), rR = ensureInReg(valR, SCRATCH2, ctx);
        switch (op) {
            case ADD -> new MipsAlu(MipsAlu.AluType.ADDU, dst, rL, rR);
            case SUB -> new MipsAlu(MipsAlu.AluType.SUBU, dst, rL, rR);
            case MUL -> new MipsAlu(MipsAlu.AluType.MUL, dst, rL, rR);
            case SDIV, SREM -> throw new IllegalStateException("Division must use HI/LO");
            case AND -> new MipsAlu(MipsAlu.AluType.AND, dst, rL, rR);
            case OR -> new MipsAlu(MipsAlu.AluType.OR, dst, rL, rR);
            case XOR -> new MipsAlu(MipsAlu.AluType.XOR, dst, rL, rR);
            case SHL -> new MipsAlu(MipsAlu.AluType.SLLV, dst, rL, rR);
            case LSHR -> new MipsAlu(MipsAlu.AluType.SRLV, dst, rL, rR);
            case ASHR -> new MipsAlu(MipsAlu.AluType.SRAV, dst, rL, rR);
        }
        storeIfSpilled(alu, dst, ctx);
    }

    private static void emitCompare(CompareInstr cmp, FuncContext ctx) {
        if (!hasStorage(cmp, ctx)) return;
        Register dst = getDstRegOrScratch(cmp, SCRATCH1, ctx);
        IrValue valL = cmp.getValueL(), valR = cmp.getValueR();
        Integer cR = OptUtil.getConstInt(valR);
        if (OptimizeConfig.ENABLE_IMMEDIATE_SELECTION
                && cmp.getCompareOp() == CompareInstr.CompareOp.SLT && cR != null && OptUtil.isSigned16(cR)) {
            new MipsAlu(MipsAlu.AluType.SLTI, dst, ensureInReg(valL, SCRATCH1, ctx), cR);
            storeIfSpilled(cmp, dst, ctx);
            return;
        }
        Register rL = ensureInReg(valL, SCRATCH1, ctx), rR = ensureInReg(valR, SCRATCH2, ctx);
        switch (cmp.getCompareOp()) {
            case SLT -> new MipsAlu(MipsAlu.AluType.SLT, dst, rL, rR);
            case SGT -> new MipsAlu(MipsAlu.AluType.SLT, dst, rR, rL);
            case SLE -> { new MipsAlu(MipsAlu.AluType.SLT, dst, rR, rL); new MipsAlu(MipsAlu.AluType.XORI, dst, dst, 1); }
            case SGE -> { new MipsAlu(MipsAlu.AluType.SLT, dst, rL, rR); new MipsAlu(MipsAlu.AluType.XORI, dst, dst, 1); }
            case EQ -> { new MipsAlu(MipsAlu.AluType.XOR, dst, rL, rR); new MipsAlu(MipsAlu.AluType.SLTIU, dst, dst, 1); }
            case NE -> { new MipsAlu(MipsAlu.AluType.XOR, dst, rL, rR); new MipsAlu(MipsAlu.AluType.SLTU, dst, Register.ZERO, dst); }
        }
        storeIfSpilled(cmp, dst, ctx);
    }

    private static void emitBranch(BranchInstr br, IrBasicBlock nextBB, FuncContext ctx) {
        IrBasicBlock trueB = br.getTrueBlock(), falseB = br.getFalseBlock();
        boolean invert = trueB == nextBB;
        IrBasicBlock takenTarget = invert ? falseB : trueB, fallTarget = invert ? trueB : falseB;

        IrValue cond = br.getCondition();
        if (cond instanceof CompareInstr cmp && ctx.fusedCompares.contains(cmp)) {
            CompareInstr.CompareOp op = invert ? OptUtil.invertCompareOp(cmp.getCompareOp()) : cmp.getCompareOp();
            emitCompareBranch(op, cmp.getValueL(), cmp.getValueR(), takenTarget.getMipsLabel(),
                    (v, s) -> ensureInReg(v, s, ctx));
        } else {
            Register rCond = ensureInReg(cond, SCRATCH1, ctx);
            new MipsBranch(invert ? MipsBranch.BranchType.BEQ : MipsBranch.BranchType.BNE, rCond, Register.ZERO, takenTarget.getMipsLabel());
        }
        if (fallTarget != nextBB) new MipsJump(MipsJump.JumpType.J, fallTarget.getMipsLabel());
    }

    //统一融合比较分支生成
    private static void emitCompareBranch(CompareInstr.CompareOp op, IrValue valL, IrValue valR, String label,
                                          BiFunction<IrValue, Register, Register> loader) {
        Integer cL = OptUtil.getConstInt(valL), cR = OptUtil.getConstInt(valR);
        if (cL != null && cR == null) {
            op = OptUtil.flipCompareOp(op);
            IrValue tmp = valL; valL = valR; valR = tmp;
            cR = cL;
        }
        if (cR != null && cR == 0) {
            Register rL = loader.apply(valL, SCRATCH1);
            switch (op) {
                case EQ -> new MipsBranch(MipsBranch.BranchType.BEQ, rL, Register.ZERO, label);
                case NE -> new MipsBranch(MipsBranch.BranchType.BNE, rL, Register.ZERO, label);
                case SLT -> new MipsBranch(MipsBranch.BranchType.BLTZ, rL, label);
                case SLE -> new MipsBranch(MipsBranch.BranchType.BLEZ, rL, label);
                case SGT -> new MipsBranch(MipsBranch.BranchType.BGTZ, rL, label);
                case SGE -> new MipsBranch(MipsBranch.BranchType.BGEZ, rL, label);
            }
            return;
        }
        if (OptimizeConfig.ENABLE_IMMEDIATE_SELECTION && cR != null) {
            if ((op == CompareInstr.CompareOp.SLT || op == CompareInstr.CompareOp.SGE) && OptUtil.isSigned16(cR)) {
                new MipsAlu(MipsAlu.AluType.SLTI, SCRATCH1, loader.apply(valL, SCRATCH1), cR);
                new MipsBranch(op == CompareInstr.CompareOp.SLT ? MipsBranch.BranchType.BNE : MipsBranch.BranchType.BEQ, SCRATCH1, Register.ZERO, label);
                return;
            }
            if ((op == CompareInstr.CompareOp.SLE || op == CompareInstr.CompareOp.SGT) && cR < Integer.MAX_VALUE && OptUtil.isSigned16(cR + 1)) {
                new MipsAlu(MipsAlu.AluType.SLTI, SCRATCH1, loader.apply(valL, SCRATCH1), cR + 1);
                new MipsBranch(op == CompareInstr.CompareOp.SLE ? MipsBranch.BranchType.BNE : MipsBranch.BranchType.BEQ, SCRATCH1, Register.ZERO, label);
                return;
            }
        }

        Register rL = loader.apply(valL, SCRATCH1), rR = loader.apply(valR, SCRATCH2);
        switch (op) {
            case EQ -> new MipsBranch(MipsBranch.BranchType.BEQ, rL, rR, label);
            case NE -> new MipsBranch(MipsBranch.BranchType.BNE, rL, rR, label);
            case SLT -> { new MipsAlu(MipsAlu.AluType.SLT, SCRATCH1, rL, rR); new MipsBranch(MipsBranch.BranchType.BNE, SCRATCH1, Register.ZERO, label); }
            case SGE -> { new MipsAlu(MipsAlu.AluType.SLT, SCRATCH1, rL, rR); new MipsBranch(MipsBranch.BranchType.BEQ, SCRATCH1, Register.ZERO, label); }
            case SGT -> { new MipsAlu(MipsAlu.AluType.SLT, SCRATCH1, rR, rL); new MipsBranch(MipsBranch.BranchType.BNE, SCRATCH1, Register.ZERO, label); }
            case SLE -> { new MipsAlu(MipsAlu.AluType.SLT, SCRATCH1, rR, rL); new MipsBranch(MipsBranch.BranchType.BEQ, SCRATCH1, Register.ZERO, label); }
        }
    }

    private static void emitLoad(LoadInstr load, FuncContext ctx) {
        if (!hasStorage(load, ctx)) return;
        Register dst = getDstRegOrScratch(load, SCRATCH1, ctx);
        MipsLsu.LsuType lsuType = (load.getIrType() == IrBaseType.INT8 || load.getIrType() == IrBaseType.INT1)
                ? MipsLsu.LsuType.LBU : MipsLsu.LsuType.LW;
        emitMemOp(lsuType, dst, load.getPointer(), ctx);
        storeIfSpilled(load, dst, ctx);
    }

    private static void emitStore(StoreInstr store, FuncContext ctx) {
        IrType targetType = ((IrPointerType) store.getPointer().getIrType()).getTargetType();
        MipsLsu.LsuType lsuType = (targetType == IrBaseType.INT8 || targetType == IrBaseType.INT1)
                ? MipsLsu.LsuType.SB : MipsLsu.LsuType.SW;
        emitMemOp(lsuType, ensureInReg(store.getValue(), SCRATCH1, ctx), store.getPointer(), ctx);
    }

    private static void emitMemOp(MipsLsu.LsuType type, Register reg, IrValue ptr, FuncContext ctx) {
        if (ptr instanceof AllocateInstr alloc && ctx.allocaOffsets.containsKey(alloc)) {
            emitLsuWithOffset(type, reg, Register.SP, ctx.allocaOffsets.get(alloc));
        } else if (ptr instanceof GepInstr gep && ctx.foldedGeps.containsKey(gep)) {
            FoldedAddr addr = ctx.foldedGeps.get(gep);
            if (addr.base instanceof AllocateInstr alloc && ctx.allocaOffsets.containsKey(alloc)) {
                emitLsuWithOffset(type, reg, Register.SP, ctx.allocaOffsets.get(alloc) + addr.byteOffset);
            } else {
                emitLsuWithOffset(type, reg, ensureInReg(addr.base, SCRATCH2, ctx), addr.byteOffset);
            }
        } else {
            new MipsLsu(type, reg, ensureInReg(ptr, SCRATCH2, ctx), 0);
        }
    }

    private static void emitGep(GepInstr gep, FuncContext ctx) {
        if (!hasStorage(gep, ctx)) return;
        Register dst = getDstRegOrScratch(gep, SCRATCH1, ctx);
        IrValue ptr = gep.getPointer(), offsetVal = gep.getOffset();
        int elemSize = MipsBuilder.getTypeSize(getGepElementType(gep));
        Integer constIdx = OptUtil.getConstInt(offsetVal);

        if (constIdx != null) {
            int byteOff = constIdx * elemSize;
            if (ptr instanceof AllocateInstr alloc && ctx.allocaOffsets.containsKey(alloc)) {
                emitSpAddr(dst, ctx.allocaOffsets.get(alloc) + byteOff);
            } else {
                Register baseReg = ensureInReg(ptr, SCRATCH1, ctx);
                if (byteOff == 0) { if (dst != baseReg) new MarsMove(dst, baseReg); }
                else if (OptUtil.isSigned16(byteOff)) new MipsAlu(MipsAlu.AluType.ADDIU, dst, baseReg, byteOff);
                else { new MarsLi(SCRATCH2, byteOff); new MipsAlu(MipsAlu.AluType.ADDU, dst, baseReg, SCRATCH2); }
            }
            storeIfSpilled(gep, dst, ctx);
            return;
        }

        Register baseReg = ensureInReg(ptr, SCRATCH1, ctx), idxReg = ensureInReg(offsetVal, SCRATCH2, ctx);
        if (elemSize == 4) {
            new MipsAlu(MipsAlu.AluType.SLL, SCRATCH2, idxReg, 2);
            new MipsAlu(MipsAlu.AluType.ADDU, dst, baseReg, SCRATCH2);
        } else if (elemSize == 1) {
            new MipsAlu(MipsAlu.AluType.ADDU, dst, baseReg, idxReg);
        } else {
            DivMulStrengthReduce.emitMulConst(SCRATCH2, idxReg, elemSize, SCRATCH2, Register.V0);
            new MipsAlu(MipsAlu.AluType.ADDU, dst, baseReg, SCRATCH2);
        }
        storeIfSpilled(gep, dst, ctx);
    }

    private static void emitCall(CallInstr call, FuncContext ctx) {
        List<Register> toSave = ctx.alloc.callerSaveAtCall.getOrDefault(call, Collections.emptyList());
        for (int i = 0; i < toSave.size(); i++) emitStoreSp(toSave.get(i), ctx.callerSaveBase + i * 4);

        List<IrValue> params = call.getParamList();
        for (int i = 4; i < params.size(); i++) emitStoreSp(ensureInReg(params.get(i), SCRATCH1, ctx), (i - 4) * 4);
        for (int i = 0; i < Math.min(4, params.size()); i++) loadValueInto(params.get(i), ARG_REGS[i], ctx);

        new MipsJump(MipsJump.JumpType.JAL, call.getTargetFunction().getMipsLabel());
        for (int i = 0; i < toSave.size(); i++) emitLoadSp(toSave.get(i), ctx.callerSaveBase + i * 4);

        if (call.getIrType() != IrBaseType.VOID && !call.getUseList().isEmpty()) {
            writeResultFromReg(call, Register.V0, ctx);
        }
    }

    /*
    Part3:融合预分析（Compare-Branch 融合与常量偏移 GEP 折叠）
     */
    private static Set<CompareInstr> findFusedCompares(IrFunction func) {
        Set<CompareInstr> fused = new HashSet<>();
        for (IrBasicBlock bb : func.getBasicBlocks()) {
            if (!(bb.getTerminator() instanceof BranchInstr br) || !(br.getCondition() instanceof CompareInstr cmp)) continue;
            if (cmp.getInBasicBlock() != bb || cmp.getUseList().size() != 1) continue;
            List<Instr> list = bb.getInstrList();
            boolean clobbered = false;
            for (int i = list.indexOf(cmp) + 1; i < list.size() - 1; i++) {
                if (list.get(i) instanceof MoveInstr mv && (mv.getDst() == cmp.getValueL() || mv.getDst() == cmp.getValueR())) {
                    clobbered = true; break;
                }
            }
            if (!clobbered) fused.add(cmp);
        }
        return fused;
    }

    private static Map<GepInstr, FoldedAddr> findFoldedGeps(IrFunction func) {
        Map<GepInstr, FoldedAddr> folded = new HashMap<>();
        for (IrBasicBlock bb : func.getBasicBlocks()) {
            List<Instr> list = bb.getInstrList();
            if (list.isEmpty()) continue;
            Map<Instr, Integer> posMap = new HashMap<>(list.size() * 2);
            for (int i = 0; i < list.size(); i++) posMap.put(list.get(i), i);

            for (int idx = 0; idx < list.size(); idx++) {
                if (!(list.get(idx) instanceof GepInstr gep)) continue;
                Integer constIdx = OptUtil.getConstInt(gep.getOffset());
                if (constIdx == null || gep.getUseList().isEmpty()) continue;
                int byteOff = constIdx * MipsBuilder.getTypeSize(getGepElementType(gep));
                if (!OptUtil.isSigned16(byteOff)) continue;

                boolean canFold = true;
                int lastUseIdx = idx;
                for (IrUse use : gep.getUseList()) {
                    IrUser user = use.getUser();
                    if (user instanceof LoadInstr ld && ld.getPointer() == gep && ld.getInBasicBlock() == bb) {
                        lastUseIdx = Math.max(lastUseIdx, posMap.getOrDefault(ld, idx));
                    } else if (user instanceof StoreInstr st && st.getPointer() == gep && st.getValue() != gep && st.getInBasicBlock() == bb) {
                        lastUseIdx = Math.max(lastUseIdx, posMap.getOrDefault(st, idx));
                    } else {
                        canFold = false; break;
                    }
                }
                if (!canFold || lastUseIdx - idx > 256) continue;
                IrValue base = gep.getPointer();
                for (int i = idx + 1; i < lastUseIdx; i++) {
                    if (list.get(i) instanceof MoveInstr mv && mv.getDst() == base) { canFold = false; break; }
                }
                if (canFold && !(base instanceof IrGlobalValue && gep.getUseList().size() > 1)) {
                    folded.put(gep, new FoldedAddr(base, byteOff));
                }
            }
        }
        return folded;
    }

    /*
    Part4:寄存器装载与栈访问辅助工具
     */
    private static boolean hasStorage(IrValue val, FuncContext ctx) {
        return ctx.alloc.regMap.containsKey(val) || ctx.spillOffsets.containsKey(val);
    }

    private static Register getDstRegOrScratch(IrValue val, Register scratch, FuncContext ctx) {
        Register r = ctx.alloc.regMap.get(val);
        return r != null ? r : scratch;
    }

    private static void storeIfSpilled(IrValue val, Register resultReg, FuncContext ctx) {
        if (!ctx.alloc.regMap.containsKey(val)) {
            Integer off = ctx.spillOffsets.get(val);
            if (off != null) emitStoreSp(resultReg, off);
        }
    }

    private static void writeResultFromReg(IrValue val, Register srcReg, FuncContext ctx) {
        Register dst = ctx.alloc.regMap.get(val);
        if (dst != null) { if (dst != srcReg) new MarsMove(dst, srcReg); }
        else { Integer off = ctx.spillOffsets.get(val); if (off != null) emitStoreSp(srcReg, off); }
    }

    private static Register ensureInReg(IrValue val, Register fallbackReg, FuncContext ctx) {
        Integer ci = OptUtil.getConstInt(val);
        if (ci != null) {
            if (ci == 0) return Register.ZERO;
            new MarsLi(fallbackReg, ci);
            return fallbackReg;
        }
        Register assigned = ctx.alloc.regMap.get(val);
        if (assigned != null) return assigned;
        loadValueInto(val, fallbackReg, ctx);
        return fallbackReg;
    }

    private static void loadValueInto(IrValue val, Register targetReg, FuncContext ctx) {
        Integer ci = OptUtil.getConstInt(val);
        if (ci != null) {
            if (ci == 0) new MarsMove(targetReg, Register.ZERO);
            else new MarsLi(targetReg, ci);
            return;
        }
        if (val instanceof IrGlobalValue || val instanceof IrConstantString) { new MarsLa(targetReg, val.getMipsLabel()); return; }
        if (val instanceof AllocateInstr alloc && ctx.allocaOffsets.containsKey(alloc)) { emitSpAddr(targetReg, ctx.allocaOffsets.get(alloc)); return; }
        Register assigned = ctx.alloc.regMap.get(val);
        if (assigned != null) { if (assigned != targetReg) new MarsMove(targetReg, assigned); return; }
        Integer off = ctx.spillOffsets.get(val);
        if (off != null) { emitLoadSp(targetReg, off); return; }
        new MarsMove(targetReg, Register.ZERO);
    }

    private static void emitAddiuSp(int delta) {
        if (OptUtil.isSigned16(delta)) new MipsAlu(MipsAlu.AluType.ADDIU, Register.SP, Register.SP, delta);
        else { new MarsLi(SCRATCH2, delta); new MipsAlu(MipsAlu.AluType.ADDU, Register.SP, Register.SP, SCRATCH2); }
    }

    private static void emitSpAddr(Register dst, int offset) {
        if (offset == 0) new MarsMove(dst, Register.SP);
        else if (OptUtil.isSigned16(offset)) new MipsAlu(MipsAlu.AluType.ADDIU, dst, Register.SP, offset);
        else { new MarsLi(SCRATCH2, offset); new MipsAlu(MipsAlu.AluType.ADDU, dst, Register.SP, SCRATCH2); }
    }

    private static void emitLoadSp(Register dst, int offset) { emitLsuWithOffset(MipsLsu.LsuType.LW, dst, Register.SP, offset); }
    private static void emitStoreSp(Register src, int offset) { emitLsuWithOffset(MipsLsu.LsuType.SW, src, Register.SP, offset); }

    private static void emitLsuWithOffset(MipsLsu.LsuType type, Register reg, Register base, int offset) {
        if (OptUtil.isSigned16(offset)) {
            new MipsLsu(type, reg, base, offset);
        } else {
            Register tmp = reg == SCRATCH2 ? Register.V0 : SCRATCH2;
            new MarsLi(tmp, offset);
            new MipsAlu(MipsAlu.AluType.ADDU, tmp, base, tmp);
            new MipsLsu(type, reg, tmp, 0);
        }
    }

    private static GraphColorAllocator.AllocationResult fallbackAllSpill(IrFunction func) {
        GraphColorAllocator.AllocationResult res = new GraphColorAllocator.AllocationResult();
        res.spilled.addAll(func.getParameterList());
        for (IrBasicBlock bb : func.getBasicBlocks()) {
            for (Instr instr : bb.getInstrList()) {
                if (instr instanceof CallInstr) res.hasCall = true;
                IrValue def = LivenessAnalysis.getDef(instr);
                if (def != null) res.spilled.add(def);
            }
        }
        return res;
    }

    private static IrType getGepElementType(GepInstr gep) {
        IrType targetType = ((IrPointerType) gep.getPointer().getIrType()).getTargetType();
        return targetType instanceof IrArrayType arr ? arr.getElementType() : targetType;
    }
}
