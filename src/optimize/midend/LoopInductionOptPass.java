package optimize.midend;

import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.instr.io.IoInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.use.IrUse;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrValue;
import optimize.OptUtil;
import optimize.OptimizeConfig;
import optimize.analysis.CfgAnalysis;
import optimize.analysis.LoopAnalysis;
import optimize.analysis.SideEffectAnalysis;

import java.util.*;

//循环归纳变量优化：O(1) 闭合公式化简、死循环删除、乘法强度削弱（IVSR）与指针 GEP 强度削弱
public class LoopInductionOptPass {

    public static class BasicIV {
        public final PhiInstr phi;
        public final IrValue init;
        public final AluInstr stepInstr;
        public final int step;
        public final IrBasicBlock preheader, latch;

        public BasicIV(PhiInstr phi, IrValue init, AluInstr stepInstr, int step, IrBasicBlock preheader, IrBasicBlock latch) {
            this.phi = phi; this.init = init; this.stepInstr = stepInstr;
            this.step = step; this.preheader = preheader; this.latch = latch;
        }
    }

    public static class CountingLoopInfo {
        public final LoopAnalysis.NaturalLoop loop;
        public final IrBasicBlock body, preheader, exitBlock;
        public final BasicIV iv;
        public final CompareInstr exitCmp;
        public final CompareInstr.CompareOp continueOp;
        public final IrValue bound;

        public CountingLoopInfo(LoopAnalysis.NaturalLoop loop, IrBasicBlock body, IrBasicBlock preheader,
                                IrBasicBlock exitBlock, BasicIV iv, CompareInstr exitCmp,
                                CompareInstr.CompareOp continueOp, IrValue bound) {
            this.loop = loop; this.body = body; this.preheader = preheader; this.exitBlock = exitBlock;
            this.iv = iv; this.exitCmp = exitCmp; this.continueOp = continueOp; this.bound = bound;
        }
    }

    public static boolean runOnFunction(IrFunction function, SideEffectAnalysis sideEffect,
                                        Set<IrBasicBlock> guardedLoops) {
        if (function.getBasicBlocks().isEmpty() || function.getBasicBlocks().size() > 2048) return false;
        boolean anyChanged = false;

        //1. 闭合公式化简 / 死循环删除（自内向外迭代，内层消除后外层可继续被消除）
        for (int iter = 0; OptimizeConfig.ENABLE_LOOP_CLOSED_FORM && iter < 16; iter++) {
            LoopAnalysis loopAnalysis = new LoopAnalysis(function);
            boolean simplified = false;
            for (LoopAnalysis.NaturalLoop loop : loopAnalysis.getLoopsInnerFirst()) {
                if (!loop.getSubLoops().isEmpty() || guardedLoops.contains(loop.getHeader())) continue;
                if (tryCloseOrDeleteLoop(loop, function, loopAnalysis.getCfg(), sideEffect, guardedLoops)) {
                    simplified = true; anyChanged = true;
                    SimplifyCfgPass.pruneAfterRewrite(function);
                    if (OptimizeConfig.ENABLE_SIMPLIFY_CFG) SimplifyCfgPass.runOnFunction(function);
                    if (OptimizeConfig.ENABLE_CONST_FOLD) ConstantFoldPass.runOnFunction(function);
                    if (OptimizeConfig.ENABLE_DCE) DeadCodeElimPass.runOnFunction(function, sideEffect);
                    break;
                }
            }
            if (!simplified) break;
        }

        //2. 归纳变量乘法强度削弱 + 指针 GEP 强度削弱
        LoopAnalysis loopAnalysis = new LoopAnalysis(function);
        for (LoopAnalysis.NaturalLoop loop : loopAnalysis.getLoopsInnerFirst()) {
            if (OptimizeConfig.ENABLE_LOOP_MUL_STRENGTH_REDUCTION) {
                anyChanged |= strengthReduceMultiplications(loop, function, loopAnalysis.getCfg());
            }
            if (OptimizeConfig.ENABLE_LOOP_GEP_STRENGTH_REDUCTION) {
                anyChanged |= strengthReducePointerGeps(loop, function, loopAnalysis.getCfg());
            }
        }
        return anyChanged;
    }

    /*
    Part1:基础归纳变量与单块底测计数循环识别
     */
    public static IrBasicBlock getUniqueOutsidePred(LoopAnalysis.NaturalLoop loop, CfgAnalysis cfg) {
        IrBasicBlock outside = null;
        for (IrBasicBlock pred : cfg.getPreds(loop.getHeader())) {
            if (!loop.contains(pred)) {
                if (outside != null) return null;
                outside = pred;
            }
        }
        return outside;
    }

    public static CountingLoopInfo matchSingleBlockCountingLoop(LoopAnalysis.NaturalLoop loop, CfgAnalysis cfg) {
        if (loop.getBlocks().size() != 1 || loop.getLatches().size() != 1 || loop.getExits().size() != 1) return null;
        IrBasicBlock body = loop.getHeader();
        if (loop.getLatches().get(0) != body) return null;
        IrBasicBlock outsidePred = getUniqueOutsidePred(loop, cfg);
        if (outsidePred == null) return null;
        IrBasicBlock exitBlock = loop.getExits().get(0);
        if (!(body.getTerminator() instanceof BranchInstr br)) return null;

        boolean trueContinues;
        if (br.getTrueBlock() == body && br.getFalseBlock() == exitBlock) trueContinues = true;
        else if (br.getFalseBlock() == body && br.getTrueBlock() == exitBlock) trueContinues = false;
        else return null;
        if (!(br.getCondition() instanceof CompareInstr cmp)) return null;

        CompareInstr.CompareOp contOp = trueContinues ? cmp.getCompareOp() : OptUtil.invertCompareOp(cmp.getCompareOp());
        Integer cL = OptUtil.getConstInt(cmp.getValueL()), cR = OptUtil.getConstInt(cmp.getValueR());

        for (BasicIV iv : findBasicIVs(loop, outsidePred, body)) {
            if (cmp.getValueL() == iv.stepInstr && LoopInvariantOptPass.isValueLoopInvariant(cmp.getValueR(), loop)) {
                return new CountingLoopInfo(loop, body, outsidePred, exitBlock, iv, cmp, contOp, cmp.getValueR());
            }
            if (cmp.getValueR() == iv.stepInstr && LoopInvariantOptPass.isValueLoopInvariant(cmp.getValueL(), loop)) {
                return new CountingLoopInfo(loop, body, outsidePred, exitBlock, iv, cmp, OptUtil.flipCompareOp(contOp), cmp.getValueL());
            }
            //识别 (bound - ivNext) op 0 与 (ivNext - bound) op 0 变形条件
            IrValue exprSide = (cR != null && cR == 0) ? cmp.getValueL() : ((cL != null && cL == 0) ? cmp.getValueR() : null);
            CompareInstr.CompareOp zeroOp = (cR != null && cR == 0) ? contOp : OptUtil.flipCompareOp(contOp);
            if (exprSide instanceof AluInstr sub && sub.getAluOp() == AluInstr.AluType.SUB) {
                if (sub.getValueL() == iv.stepInstr && LoopInvariantOptPass.isValueLoopInvariant(sub.getValueR(), loop)) {
                    return new CountingLoopInfo(loop, body, outsidePred, exitBlock, iv, cmp, zeroOp, sub.getValueR());
                }
                if (sub.getValueR() == iv.stepInstr && LoopInvariantOptPass.isValueLoopInvariant(sub.getValueL(), loop)) {
                    return new CountingLoopInfo(loop, body, outsidePred, exitBlock, iv, cmp, OptUtil.flipCompareOp(zeroOp), sub.getValueL());
                }
            }
        }
        return null;
    }

    public static List<BasicIV> findBasicIVs(LoopAnalysis.NaturalLoop loop, IrBasicBlock preheader, IrBasicBlock latch) {
        List<BasicIV> result = new ArrayList<>();
        for (Instr instr : loop.getHeader().getInstrList()) {
            if (!(instr instanceof PhiInstr phi)) break;
            if (phi.getIrType() != IrBaseType.INT32 || phi.getIncomingCount() != 2) continue;
            IrValue init = phi.getIncomingValueForBlock(preheader);
            IrValue next = phi.getIncomingValueForBlock(latch);
            if (init == null || !(next instanceof AluInstr stepAlu)) continue;

            if (stepAlu.getAluOp() == AluInstr.AluType.ADD) {
                if (stepAlu.getValueL() == phi && stepAlu.getValueR() instanceof IrConstantInt c && c.getValue() != 0) {
                    result.add(new BasicIV(phi, init, stepAlu, c.getValue(), preheader, latch));
                } else if (stepAlu.getValueR() == phi && stepAlu.getValueL() instanceof IrConstantInt c && c.getValue() != 0) {
                    result.add(new BasicIV(phi, init, stepAlu, c.getValue(), preheader, latch));
                }
            } else if (stepAlu.getAluOp() == AluInstr.AluType.SUB
                    && stepAlu.getValueL() == phi && stepAlu.getValueR() instanceof IrConstantInt c && c.getValue() != 0) {
                result.add(new BasicIV(phi, init, stepAlu, -c.getValue(), preheader, latch));
            }
        }
        return result;
    }

    /*
    Part2:O(1) 闭合公式化简与死循环删除
     */
    private static boolean tryCloseOrDeleteLoop(LoopAnalysis.NaturalLoop loop, IrFunction function,
                                                CfgAnalysis cfg, SideEffectAnalysis sideEffect,
                                                Set<IrBasicBlock> guardedLoops) {
        CountingLoopInfo info = matchSingleBlockCountingLoop(loop, cfg);
        if (info == null) return false;
        boolean subtractionTest = info.exitCmp.getValueL() != info.iv.stepInstr
                && info.exitCmp.getValueR() != info.iv.stepInstr;
        IrBasicBlock body = info.body, preheader = info.preheader, exitBlock = info.exitBlock;

        //1. 确认循环体无副作用、无潜在除零
        for (Instr instr : body.getInstrList()) {
            if (instr instanceof StoreInstr || instr instanceof IoInstr || instr instanceof AllocateInstr) return false;
            if (instr instanceof CallInstr call
                    && (sideEffect == null || !sideEffect.canDiscardCall(call.getTargetFunction()))) return false;
            if (instr instanceof AluInstr alu && (alu.getAluOp() == AluInstr.AluType.SDIV || alu.getAluOp() == AluInstr.AluType.SREM)) {
                Integer r = OptUtil.getConstInt(alu.getValueR());
                if (r == null || r == 0) return false;
            }
        }

        //2. 判断步长与终止条件是否可计算精确迭代次数 TC
        int step = info.iv.step;
        if (step == 0) return false;
        boolean isInc = step > 0, isNe = info.continueOp == CompareInstr.CompareOp.NE, inclusive = false;
        boolean canComputeTC = false;
        if (isInc && (info.continueOp == CompareInstr.CompareOp.SLT || info.continueOp == CompareInstr.CompareOp.SLE)) {
            canComputeTC = true; inclusive = info.continueOp == CompareInstr.CompareOp.SLE;
        } else if (!isInc && (info.continueOp == CompareInstr.CompareOp.SGT || info.continueOp == CompareInstr.CompareOp.SGE)) {
            canComputeTC = true; inclusive = info.continueOp == CompareInstr.CompareOp.SGE;
        } else if (isNe && (step == 1 || step == -1)) {
            canComputeTC = true;
        }
        if (!canComputeTC) return false;

        Integer cInit = OptUtil.getConstInt(info.iv.init), cBound = OptUtil.getConstInt(info.bound);
        Integer constTC = null;
        boolean guardedFastPath = false;
        if (cInit != null && cBound != null) {
            if (isNe) {
                long dist = step == 1 ? (long) cBound - cInit : (long) cInit - cBound;
                if (dist < 1 || dist > Integer.MAX_VALUE) return false;
                constTC = (int) dist;
            } else {
                long absStep = Math.abs((long) step);
                long diff = isInc ? ((long) cBound - (long) cInit) : ((long) cInit - (long) cBound);
                long tc = inclusive ? (diff < 0 ? 1 : (diff / absStep) + 1) : (diff <= 0 ? 1 : ((diff - 1) / absStep) + 1);
                long finalIv = (long) cInit + tc * (long) step;
                if (tc < 1 || tc > Integer.MAX_VALUE || finalIv < Integer.MIN_VALUE || finalIv > Integer.MAX_VALUE) return false;
                if (subtractionTest && (!fitsEitherSignedDifference((long) cInit + step, cBound)
                        || !fitsEitherSignedDifference(finalIv, cBound))) return false;
                constTC = (int) tc;
            }
        } else {
            if (!isGuardedEntry(preheader, body, cfg, info.iv.init, info.bound, info.continueOp)) return false;
            if (Math.abs((long) step) > 64) return false;
            guardedFastPath = subtractionTest || !hasSafeDynamicTripCount(info, inclusive, isNe);
        }

        //死循环删除
        List<Instr> escaped = new ArrayList<>();
        for (Instr instr : body.getInstrList()) {
            for (IrUse use : instr.getUseList()) {
                if (use.getUser() instanceof Instr u && u.getInBasicBlock() != null && !loop.contains(u.getInBasicBlock())) {
                    escaped.add(instr);
                    break;
                }
            }
        }
        if (escaped.isEmpty() && !guardedFastPath) {
            bypassLoop(body, LoopAnalysis.ensurePreheader(loop, function, cfg), exitBlock, Collections.emptyMap());
            return true;
        }

        Map<Instr, ClosedFormSpec> specs = new LinkedHashMap<>();
        for (Instr esc : escaped) {
            ClosedFormSpec spec = analyzeClosedForm(esc, info);
            if (spec == null) return false;
            specs.put(esc, spec);
        }

        //数学公式消除循环（只能处理符合公式的部分）
        IrBasicBlock pre = LoopAnalysis.ensurePreheader(loop, function, cfg);
        if (guardedFastPath) {
            guardAndBypass(function, info, pre, specs, inclusive);
            guardedLoops.add(body);
            return true;
        }

        IrValue tcVal = constTC != null ? new IrConstantInt(constTC)
                : emitTripCount(pre, emitDistance(pre, info), Math.abs(step), inclusive);
        Map<Instr, IrValue> replacements = new LinkedHashMap<>();
        for (Map.Entry<Instr, ClosedFormSpec> e : specs.entrySet()) {
            replacements.put(e.getKey(), emitClosedForm(e.getValue(), tcVal, info, pre));
        }
        bypassLoop(body, pre, exitBlock, replacements);
        return true;
    }

    private static boolean fitsEitherSignedDifference(long a, long b) {
        return Math.abs(a - b) <= Integer.MAX_VALUE;
    }

    private static IrValue emitDistance(IrBasicBlock block, CountingLoopInfo info) {
        boolean increasing = info.iv.step > 0;
        return emitAlu(block, AluInstr.AluType.SUB,
                increasing ? info.bound : info.iv.init, increasing ? info.iv.init : info.bound);
    }

    private static IrValue emitTripCount(IrBasicBlock block, IrValue distance, int stride, boolean inclusive) {
        if (stride == 1) {
            return inclusive ? emitAlu(block, AluInstr.AluType.ADD, distance, new IrConstantInt(1)) : distance;
        }
        IrValue dividend = inclusive ? distance : emitAlu(block, AluInstr.AluType.SUB, distance, new IrConstantInt(1));
        IrValue quotient = emitAlu(block, AluInstr.AluType.SDIV, dividend, new IrConstantInt(stride));
        return emitAlu(block, AluInstr.AluType.ADD, quotient, new IrConstantInt(1));
    }

    private static void guardAndBypass(IrFunction function, CountingLoopInfo info, IrBasicBlock pre,
                                       Map<Instr, ClosedFormSpec> specs, boolean inclusive) {
        IrBasicBlock body = info.body;
        IrBasicBlock fast = new IrBasicBlock(IrBuilder.nextOptBlockName("loop_closed"));
        IrBasicBlock join = new IrBasicBlock(IrBuilder.nextOptBlockName("loop_join"));
        function.addBasicBlockBefore(body, fast);
        function.addBasicBlockBefore(info.exitBlock, join);

        int stride = Math.abs(info.iv.step);
        boolean increasing = info.iv.step > 0;
        IrValue start = increasing ? info.iv.init : info.bound;
        IrValue end = increasing ? info.bound : info.iv.init;
        IrValue distance = emitDistance(pre, info);
        // Signed order plus a nonnegative wrapped difference proves the true distance fits i32.
        CompareInstr.CompareOp order = inclusive ? CompareInstr.CompareOp.SLE : CompareInstr.CompareOp.SLT;
        IrValue ordered = emitCheck(pre, order, start, end);
        IrValue fits = emitCheck(pre, CompareInstr.CompareOp.SGE, distance, new IrConstantInt(0));
        IrValue safe = emitAlu(pre, AluInstr.AluType.AND, ordered, fits);

        int overshoot = inclusive ? stride : stride - 1;
        if (overshoot != 0) {
            var boundOp = increasing ? CompareInstr.CompareOp.SLE : CompareInstr.CompareOp.SGE;
            int limit = increasing ? Integer.MAX_VALUE - overshoot : Integer.MIN_VALUE + overshoot;
            IrValue boundFits = emitCheck(pre, boundOp, info.bound, new IrConstantInt(limit));
            safe = emitAlu(pre, AluInstr.AluType.AND, safe, boundFits);
        }
        if (inclusive && stride == 1) {
            IrValue countFits = emitCheck(pre, CompareInstr.CompareOp.NE, distance,
                    new IrConstantInt(Integer.MAX_VALUE));
            safe = emitAlu(pre, AluInstr.AluType.AND, safe, countFits);
        }
        CompareInstr useFast = new CompareInstr(IrBuilder.nextOptVarName(), CompareInstr.CompareOp.NE,
                safe, new IrConstantInt(0));
        pre.removeInstr(pre.getTerminator());
        pre.addInstr(useFast);
        pre.addInstr(new BranchInstr(useFast, fast, body));

        IrValue tripCount = specs.isEmpty() ? null : emitTripCount(fast, distance, stride, inclusive);
        for (Map.Entry<Instr, ClosedFormSpec> entry : specs.entrySet()) {
            Instr original = entry.getKey();
            IrValue closed = emitClosedForm(entry.getValue(), tripCount, info, fast);
            PhiInstr merged = new PhiInstr(IrBuilder.nextOptVarName(), original.getIrType());
            original.replaceUsesWithIf(merged, user -> user instanceof Instr use && use.getInBasicBlock() != body);
            merged.addIncoming(original, body);
            merged.addIncoming(closed, fast);
            join.addInstr(merged);
        }
        for (Instr instr : info.exitBlock.getInstrList()) {
            if (!(instr instanceof PhiInstr phi)) break;
            phi.replaceIncomingBlock(body, join);
        }
        CfgAnalysis.redirectTerminator(body, info.exitBlock, join);
        fast.addInstr(new JumpInstr(join));
        join.addInstr(new JumpInstr(info.exitBlock));
    }

    private static IrValue emitCheck(IrBasicBlock block, CompareInstr.CompareOp op, IrValue left, IrValue right) {
        CompareInstr compare = new CompareInstr(IrBuilder.nextOptVarName(), op, left, right);
        ExtendInstr extended = new ExtendInstr(IrBuilder.nextOptVarName(), compare, IrBaseType.INT32);
        block.addInstrBeforeTerminator(compare);
        block.addInstrBeforeTerminator(extended);
        return extended;
    }

    private record IntRange(long min, long max) {}

    private static IntRange knownRange(IrValue value) {
        Integer constant = OptUtil.getConstInt(value);
        if (constant != null) return new IntRange(constant, constant);
        if (value instanceof ExtendInstr ext) {
            IrValue origin = ext.getOriginValue();
            if (origin.getIrType() == IrBaseType.INT8) return new IntRange(0, 255);
            if (origin.getIrType() == IrBaseType.INT1) return new IntRange(0, 1);
        }
        return new IntRange(Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    private static boolean hasSafeDynamicTripCount(CountingLoopInfo info, boolean inclusive, boolean isNe) {
        int step = info.iv.step;
        long stride = Math.abs((long) step);
        if (stride > 64) return false;

        IntRange init = knownRange(info.iv.init);
        IntRange bound = knownRange(info.bound);
        boolean increasing = step > 0;
        // An inequality guard gives the direction. A != guard alone does not.
        if (isNe && (increasing ? init.max() > bound.min() : init.min() < bound.max())) return false;

        long maxDistance = increasing ? bound.max() - init.min() : init.max() - bound.min();
        if (maxDistance > Integer.MAX_VALUE) return false;
        if (inclusive && maxDistance / stride + 1 > Integer.MAX_VALUE) return false;

        // The last increment may cross the bound by up to this much.
        long overshoot = inclusive ? stride : stride - 1;
        return increasing ? bound.max() + overshoot <= Integer.MAX_VALUE
                : bound.min() - overshoot >= Integer.MIN_VALUE;
    }

    private enum RecurrenceKind { IV_FINAL, IV_BEFORE_LAST, XOR_INVARIANT, LINEAR_ACC }

    private static class LinearDecomp {
        int selfCoeff = 0, constTerm = 0;
        final Map<PhiInstr, Integer> firstOrderPhis = new LinkedHashMap<>();
        final Map<IrValue, Integer> invariants = new LinkedHashMap<>();
    }

    private static class ClosedFormSpec {
        final RecurrenceKind kind;
        final IrValue initVal, delta;
        final LinearDecomp linear;
        final Map<PhiInstr, IrValue> phiInits, phiSteps;
        final boolean afterStep;

        ClosedFormSpec(RecurrenceKind kind, IrValue initVal, IrValue delta, boolean afterStep) {
            this.kind = kind; this.initVal = initVal; this.delta = delta;
            this.linear = null; this.phiInits = null; this.phiSteps = null; this.afterStep = afterStep;
        }

        ClosedFormSpec(IrValue initVal, LinearDecomp linear, Map<PhiInstr, IrValue> phiInits,
                       Map<PhiInstr, IrValue> phiSteps, boolean afterStep) {
            this.kind = RecurrenceKind.LINEAR_ACC; this.initVal = initVal; this.delta = null;
            this.linear = linear; this.phiInits = phiInits; this.phiSteps = phiSteps; this.afterStep = afterStep;
        }
    }

    private static ClosedFormSpec analyzeClosedForm(Instr esc, CountingLoopInfo info) {
        if (esc == info.iv.stepInstr) return new ClosedFormSpec(RecurrenceKind.IV_FINAL, info.iv.init, null, true);
        if (esc == info.iv.phi) return new ClosedFormSpec(RecurrenceKind.IV_BEFORE_LAST, info.iv.init, null, false);

        PhiInstr targetPhi = null;
        boolean isAfterStep = false;
        if (esc instanceof PhiInstr phi && phi.getInBasicBlock() == info.body) {
            targetPhi = phi;
        } else {
            for (Instr instr : info.body.getInstrList()) {
                if (!(instr instanceof PhiInstr phi)) break;
                if (phi.getIncomingValueForBlock(info.body) == esc) { targetPhi = phi; isAfterStep = true; break; }
            }
        }
        if (targetPhi == null || targetPhi.getIrType() != IrBaseType.INT32) return null;
        IrValue acc0 = targetPhi.getIncomingValueForBlock(info.preheader);
        IrValue accNext = targetPhi.getIncomingValueForBlock(info.body);
        if (acc0 == null || accNext == null) return null;

        //异或累加：acc = phi(acc0, acc ^ inv)
        if (accNext instanceof AluInstr upd && upd.getAluOp() == AluInstr.AluType.XOR) {
            IrValue other = upd.getValueL() == targetPhi ? upd.getValueR() : (upd.getValueR() == targetPhi ? upd.getValueL() : null);
            if (other != null && LoopInvariantOptPass.isValueLoopInvariant(other, info.loop)) {
                return new ClosedFormSpec(RecurrenceKind.XOR_INVARIANT, acc0, other, isAfterStep);
            }
        }

        //识别所有一阶等差 Phi（p = phi(p0, p + invStep)）
        Map<PhiInstr, IrValue> firstOrderInits = new LinkedHashMap<>(), firstOrderSteps = new LinkedHashMap<>();
        for (Instr instr : info.body.getInstrList()) {
            if (!(instr instanceof PhiInstr phi)) break;
            if (phi.getIrType() != IrBaseType.INT32 || phi.getIncomingCount() != 2) continue;
            IrValue pInit = phi.getIncomingValueForBlock(info.preheader), pNext = phi.getIncomingValueForBlock(info.body);
            if (pInit == null || pNext == null) continue;
            IrValue pStep = extractInvariantAddStep(phi, pNext, info.loop);
            if (pStep != null) { firstOrderInits.put(phi, pInit); firstOrderSteps.put(phi, pStep); }
        }

        LinearDecomp decomp = new LinearDecomp();
        if (!decomposeLinear(accNext, 1, targetPhi, firstOrderInits.keySet(), info.loop, decomp, 12) || decomp.selfCoeff != 1) {
            return null;
        }
        decomp.firstOrderPhis.entrySet().removeIf(e -> e.getValue() == 0);
        decomp.invariants.entrySet().removeIf(e -> e.getValue() == 0);
        return new ClosedFormSpec(acc0, decomp, firstOrderInits, firstOrderSteps, isAfterStep);
    }

    private static boolean decomposeLinear(IrValue val, int scale, PhiInstr targetPhi, Set<PhiInstr> firstOrderPhis,
                                           LoopAnalysis.NaturalLoop loop, LinearDecomp out, int depth) {
        if (scale == 0) return true;
        if (val == targetPhi) { out.selfCoeff += scale; return true; }
        Integer c = OptUtil.getConstInt(val);
        if (c != null) { out.constTerm += scale * c; return true; }
        if (LoopInvariantOptPass.isValueLoopInvariant(val, loop)) { out.invariants.merge(val, scale, Integer::sum); return true; }
        if (val instanceof PhiInstr phi && firstOrderPhis.contains(phi)) { out.firstOrderPhis.merge(phi, scale, Integer::sum); return true; }
        if (depth <= 0 || !(val instanceof AluInstr alu)) return false;

        return switch (alu.getAluOp()) {
            case ADD -> decomposeLinear(alu.getValueL(), scale, targetPhi, firstOrderPhis, loop, out, depth - 1)
                    && decomposeLinear(alu.getValueR(), scale, targetPhi, firstOrderPhis, loop, out, depth - 1);
            case SUB -> decomposeLinear(alu.getValueL(), scale, targetPhi, firstOrderPhis, loop, out, depth - 1)
                    && decomposeLinear(alu.getValueR(), -scale, targetPhi, firstOrderPhis, loop, out, depth - 1);
            case MUL -> {
                Integer cl = OptUtil.getConstInt(alu.getValueL()), cr = OptUtil.getConstInt(alu.getValueR());
                if (cl != null) yield decomposeLinear(alu.getValueR(), scale * cl, targetPhi, firstOrderPhis, loop, out, depth - 1);
                if (cr != null) yield decomposeLinear(alu.getValueL(), scale * cr, targetPhi, firstOrderPhis, loop, out, depth - 1);
                yield false;
            }
            case SHL -> {
                Integer sh = OptUtil.getConstInt(alu.getValueR());
                yield sh != null && decomposeLinear(alu.getValueL(), scale * (1 << (sh & 31)), targetPhi, firstOrderPhis, loop, out, depth - 1);
            }
            default -> false;
        };
    }

    private static IrValue extractInvariantAddStep(PhiInstr phi, IrValue nextVal, LoopAnalysis.NaturalLoop loop) {
        if (nextVal == phi) return new IrConstantInt(0);
        if (!(nextVal instanceof AluInstr alu)) return null;
        if (alu.getAluOp() == AluInstr.AluType.ADD) {
            if (alu.getValueL() == phi && LoopInvariantOptPass.isValueLoopInvariant(alu.getValueR(), loop)) return alu.getValueR();
            if (alu.getValueR() == phi && LoopInvariantOptPass.isValueLoopInvariant(alu.getValueL(), loop)) return alu.getValueL();
        } else if (alu.getAluOp() == AluInstr.AluType.SUB && alu.getValueL() == phi
                && alu.getValueR() instanceof IrConstantInt c && c.getValue() != Integer.MIN_VALUE) {
            return new IrConstantInt(-c.getValue());
        }
        return null;
    }

    private static IrValue emitClosedForm(ClosedFormSpec spec, IrValue tc, CountingLoopInfo info, IrBasicBlock pre) {
        IrValue n = spec.afterStep ? tc : emitAlu(pre, AluInstr.AluType.SUB, tc, new IrConstantInt(1));
        return switch (spec.kind) {
            case IV_FINAL, IV_BEFORE_LAST -> {
                IrValue delta = emitAlu(pre, AluInstr.AluType.MUL, n, new IrConstantInt(info.iv.step));
                yield emitAlu(pre, AluInstr.AluType.ADD, spec.initVal, delta);
            }
            case XOR_INVARIANT -> {
                IrValue parity = emitAlu(pre, AluInstr.AluType.AND, n, new IrConstantInt(1));
                IrValue mask = emitAlu(pre, AluInstr.AluType.SUB, new IrConstantInt(0), parity);
                IrValue masked = emitAlu(pre, AluInstr.AluType.AND, spec.delta, mask);
                yield emitAlu(pre, AluInstr.AluType.XOR, spec.initVal, masked);
            }
            case LINEAR_ACC -> {
                //acc_N = acc_0 + N * baseDelta + (N*(N-1)/2) * stepDelta（模 2^32 精确）
                LinearDecomp d = spec.linear;
                IrValue baseDelta = d.constTerm != 0 ? new IrConstantInt(d.constTerm) : null;
                for (Map.Entry<IrValue, Integer> e : d.invariants.entrySet()) {
                    baseDelta = addScaledTerm(baseDelta, e.getKey(), e.getValue(), pre);
                }
                IrValue stepDelta = null;
                for (Map.Entry<PhiInstr, Integer> e : d.firstOrderPhis.entrySet()) {
                    baseDelta = addScaledTerm(baseDelta, spec.phiInits.get(e.getKey()), e.getValue(), pre);
                    stepDelta = addScaledTerm(stepDelta, spec.phiSteps.get(e.getKey()), e.getValue(), pre);
                }
                IrValue res = spec.initVal;
                if (baseDelta != null) {
                    res = emitAlu(pre, AluInstr.AluType.ADD, res, emitAlu(pre, AluInstr.AluType.MUL, n, baseDelta));
                }
                if (stepDelta != null) {
                    IrValue nm1 = emitAlu(pre, AluInstr.AluType.SUB, n, new IrConstantInt(1));
                    IrValue odd = emitAlu(pre, AluInstr.AluType.AND, n, new IrConstantInt(1));
                    IrValue even = emitAlu(pre, AluInstr.AluType.SUB, new IrConstantInt(1), odd);
                    IrValue tri = emitAlu(pre, AluInstr.AluType.MUL,
                            emitAlu(pre, AluInstr.AluType.LSHR, n, even),
                            emitAlu(pre, AluInstr.AluType.LSHR, nm1, odd));
                    res = emitAlu(pre, AluInstr.AluType.ADD, res, emitAlu(pre, AluInstr.AluType.MUL, tri, stepDelta));
                }
                yield res;
            }
        };
    }

    private static AluInstr emitAlu(IrBasicBlock bb, AluInstr.AluType op, IrValue l, IrValue r) {
        AluInstr instr = new AluInstr(IrBuilder.nextOptVarName(), op, l, r);
        bb.addInstrBeforeTerminator(instr);
        return instr;
    }

    private static IrValue addScaledTerm(IrValue acc, IrValue val, int coeff, IrBasicBlock pre) {
        if (coeff == 0 || val == null) return acc;
        Integer cVal = OptUtil.getConstInt(val);
        IrValue term;
        if (cVal != null) {
            if (cVal * coeff == 0) return acc;
            term = new IrConstantInt(cVal * coeff);
        } else if (coeff == 1) {
            term = val;
        } else if (coeff == -1) {
            term = emitAlu(pre, AluInstr.AluType.SUB, new IrConstantInt(0), val);
        } else {
            term = emitAlu(pre, AluInstr.AluType.MUL, val, new IrConstantInt(coeff));
        }
        return acc == null ? term : emitAlu(pre, AluInstr.AluType.ADD, acc, term);
    }

    public static void bypassLoop(IrBasicBlock body, IrBasicBlock preheader, IrBasicBlock exitBlock,
                                  Map<Instr, IrValue> replacements) {
        for (Map.Entry<Instr, IrValue> entry : replacements.entrySet()) {
            entry.getKey().replaceUsesWithIf(entry.getValue(), user -> !(user instanceof Instr u) || u.getInBasicBlock() != body);
        }
        for (Instr instr : exitBlock.getInstrList()) {
            if (!(instr instanceof PhiInstr phi)) break;
            phi.replaceIncomingBlock(body, preheader);
        }
        Instr preTerm = preheader.getTerminator();
        if (preTerm != null) preheader.removeInstr(preTerm);
        preheader.addInstr(new JumpInstr(exitBlock));
    }

    private static boolean isGuardedEntry(IrBasicBlock outsidePred, IrBasicBlock body, CfgAnalysis cfg,
                                          IrValue init, IrValue bound, CompareInstr.CompareOp continueOp) {
        if (outsidePred.getTerminator() instanceof BranchInstr guardBr) {
            return checkGuardBranch(guardBr, body, init, bound, continueOp);
        }
        List<IrBasicBlock> preds = cfg.getPreds(outsidePred);
        if (preds.size() != 1 || !(preds.get(0).getTerminator() instanceof BranchInstr guardBr)) return false;
        return checkGuardBranch(guardBr, outsidePred, init, bound, continueOp);
    }

    private static boolean checkGuardBranch(BranchInstr guardBr, IrBasicBlock enterTarget,
                                            IrValue init, IrValue bound, CompareInstr.CompareOp continueOp) {
        if (!(guardBr.getCondition() instanceof CompareInstr cmp)) return false;
        boolean trueEnters;
        if (guardBr.getTrueBlock() == enterTarget) trueEnters = true;
        else if (guardBr.getFalseBlock() == enterTarget) trueEnters = false;
        else return false;
        CompareInstr.CompareOp guardOp = trueEnters ? cmp.getCompareOp() : OptUtil.invertCompareOp(cmp.getCompareOp());
        if (OptUtil.sameValue(cmp.getValueL(), init) && OptUtil.sameValue(cmp.getValueR(), bound) && guardOp == continueOp) return true;
        if (OptUtil.sameValue(cmp.getValueR(), init) && OptUtil.sameValue(cmp.getValueL(), bound)
                && OptUtil.flipCompareOp(guardOp) == continueOp) return true;

        IrValue expr = cmp.getValueL();
        if (Integer.valueOf(0).equals(OptUtil.getConstInt(expr))) {
            expr = cmp.getValueR();
            guardOp = OptUtil.flipCompareOp(guardOp);
        } else if (!Integer.valueOf(0).equals(OptUtil.getConstInt(cmp.getValueR()))) {
            return false;
        }
        if (!(expr instanceof AluInstr sub) || sub.getAluOp() != AluInstr.AluType.SUB) return false;
        return (OptUtil.sameValue(sub.getValueL(), init) && OptUtil.sameValue(sub.getValueR(), bound) && guardOp == continueOp)
                || (OptUtil.sameValue(sub.getValueR(), init) && OptUtil.sameValue(sub.getValueL(), bound)
                && OptUtil.flipCompareOp(guardOp) == continueOp);
    }

    private static boolean strengthReduceMultiplications(LoopAnalysis.NaturalLoop loop, IrFunction function,
            CfgAnalysis cfg) {
        //循环内乘法转化为加法
        if (loop.getLatches().size() != 1) return false;
        IrBasicBlock latch = loop.getLatches().get(0);
        IrBasicBlock outsidePred = getUniqueOutsidePred(loop, cfg);
        if (outsidePred == null) return false;
        List<BasicIV> ivs = findBasicIVs(loop, outsidePred, latch);
        if (ivs.isEmpty()) return false;
        Map<PhiInstr, BasicIV> phiToIv = new HashMap<>();
        for (BasicIV iv : ivs) phiToIv.put(iv.phi, iv);

        int reduced = 0;
        boolean changed = false;
        IrBasicBlock preheader = null;
        for (IrBasicBlock bb : new ArrayList<>(loop.getBlocks())) {
            for (Instr instr : new ArrayList<>(bb.getInstrList())) {
                if (reduced >= 4) return changed;
                if (!(instr instanceof AluInstr mul) || mul.getAluOp() != AluInstr.AluType.MUL) continue;

                BasicIV iv = null; IrValue factor = null;
                if (mul.getValueL() instanceof PhiInstr p && phiToIv.containsKey(p)
                        && LoopInvariantOptPass.isValueLoopInvariant(mul.getValueR(), loop)) {
                    iv = phiToIv.get(p); factor = mul.getValueR();
                } else if (mul.getValueR() instanceof PhiInstr p && phiToIv.containsKey(p)
                        && LoopInvariantOptPass.isValueLoopInvariant(mul.getValueL(), loop)) {
                    iv = phiToIv.get(p); factor = mul.getValueL();
                }
                if (iv == null || factor == null) continue;
                Integer cFactor = OptUtil.getConstInt(factor);
                if (cFactor != null && (cFactor == 0 || cFactor == 1 || (cFactor > 0 && (cFactor & (cFactor - 1)) == 0))) continue;

                if (preheader == null) preheader = LoopAnalysis.ensurePreheader(loop, function, cfg);
                IrValue derivedInit = emitAlu(preheader, AluInstr.AluType.MUL, iv.init, factor);
                IrValue derivedStep = iv.step == 1 ? factor
                        : emitAlu(preheader, AluInstr.AluType.MUL, factor, new IrConstantInt(iv.step));

                PhiInstr derivedPhi = new PhiInstr(IrBuilder.nextOptVarName(), IrBaseType.INT32);
                loop.getHeader().addInstrAtHead(derivedPhi);
                AluInstr derivedNext = emitAlu(latch, AluInstr.AluType.ADD, derivedPhi, derivedStep);
                derivedPhi.addIncoming(derivedInit, preheader);
                derivedPhi.addIncoming(derivedNext, latch);

                mul.replaceAllUsesWith(derivedPhi);
                mul.eraseFromParent();
                reduced++;
                changed = true;
            }
        }
        return changed;
    }

    private static boolean strengthReducePointerGeps(LoopAnalysis.NaturalLoop loop, IrFunction function,
            CfgAnalysis cfg) {
        //数组转指针，下标转化为加法
        if (!loop.getSubLoops().isEmpty() || loop.getLatches().size() != 1) return false;
        IrBasicBlock latch = loop.getLatches().get(0);
        IrBasicBlock outsidePred = getUniqueOutsidePred(loop, cfg);
        if (outsidePred == null) return false;
        List<BasicIV> ivs = findBasicIVs(loop, outsidePred, latch);
        if (ivs.isEmpty()) return false;
        Map<PhiInstr, BasicIV> phiToIv = new HashMap<>();
        for (BasicIV iv : ivs) phiToIv.put(iv.phi, iv);

        int existingPhis = 0;
        for (Instr instr : loop.getHeader().getInstrList()) {
            if (instr instanceof PhiInstr) existingPhis++;
            else break;
        }
        if (existingPhis >= 6) return false;

        int added = 0;
        boolean changed = false;
        IrBasicBlock preheader = null;
        for (IrBasicBlock bb : new ArrayList<>(loop.getBlocks())) {
            for (Instr instr : new ArrayList<>(bb.getInstrList())) {
                if (added >= 3 || existingPhis + added >= 8) return changed;
                if (!(instr instanceof GepInstr gep)) continue;
                if (!(gep.getOffset() instanceof PhiInstr ivPhi) || !phiToIv.containsKey(ivPhi)) continue;
                IrValue basePtr = gep.getPointer();
                if (!LoopInvariantOptPass.isValueLoopInvariant(basePtr, loop) || basePtr instanceof IrGlobalValue) continue;
                BasicIV iv = phiToIv.get(ivPhi);
                if (Math.abs(iv.step) > 1024) continue;

                if (preheader == null) preheader = LoopAnalysis.ensurePreheader(loop, function, cfg);
                GepInstr ptrInit = new GepInstr(IrBuilder.nextOptVarName(), basePtr, iv.init);
                preheader.addInstrBeforeTerminator(ptrInit);

                PhiInstr ptrPhi = new PhiInstr(IrBuilder.nextOptVarName(), gep.getIrType());
                loop.getHeader().addInstrAtHead(ptrPhi);
                GepInstr ptrNext = new GepInstr(IrBuilder.nextOptVarName(), ptrPhi, new IrConstantInt(iv.step));
                latch.addInstrBeforeTerminator(ptrNext);
                ptrPhi.addIncoming(ptrInit, preheader);
                ptrPhi.addIncoming(ptrNext, latch);

                gep.replaceAllUsesWith(ptrPhi);
                gep.eraseFromParent();
                added++;
                changed = true;
            }
        }
        return changed;
    }
}
