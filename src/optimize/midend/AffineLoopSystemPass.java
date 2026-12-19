package optimize.midend;

import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.type.IrBaseType;
import midend.llvm.use.IrUse;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import optimize.OptUtil;
import optimize.analysis.CfgAnalysis;
import optimize.analysis.LoopAnalysis;

import java.util.*;

//耦合仿射循环系统的矩阵快速幂闭合优化（在模 2^32 环上精确计算 M^(N-1)）
public class AffineLoopSystemPass {

    private static final int MAX_PHIS = 8;
    private static final int MAX_BASIS = 14;

    public static boolean runOnFunction(IrFunction function) {
        if (function.getBasicBlocks().isEmpty() || function.getBasicBlocks().size() > 2048) return false;
        boolean anyChanged = false;
        for (int iter = 0; iter < 16; iter++) {
            LoopAnalysis loopAnalysis = new LoopAnalysis(function);
            boolean changed = false;
            for (LoopAnalysis.NaturalLoop loop : loopAnalysis.getLoopsInnerFirst()) {
                if (!loop.getSubLoops().isEmpty()) continue;
                if (tryCollapseAffineLoop(loop, function, loopAnalysis.getCfg())) {
                    changed = true; anyChanged = true;
                    SimplifyCfgPass.runOnFunction(function);
                    ConstantFoldPass.runOnFunction(function);
                    break;
                }
            }
            if (!changed) break;
        }
        return anyChanged;
    }

    private static boolean tryCollapseAffineLoop(LoopAnalysis.NaturalLoop loop, IrFunction function, CfgAnalysis cfg) {
        LoopInductionOptPass.CountingLoopInfo info = LoopInductionOptPass.matchSingleBlockCountingLoop(loop, cfg);
        if (info == null) return false;

        Integer cInit = OptUtil.getConstInt(info.iv.init), cBound = OptUtil.getConstInt(info.bound);
        if (cInit == null || cBound == null || info.iv.step == 0) return false;
        Long tripCount = computeExactConstTrips(cInit, cBound, info.iv.step, info.continueOp);
        if (tripCount == null || tripCount < 1) return false;

        IrBasicBlock body = info.body, outsidePred = info.preheader, exitBlock = info.exitBlock;

        /*
        Part1:校验循环体仅含纯线性整数算术并构建状态基向量
         */
        List<PhiInstr> phis = new ArrayList<>();
        Set<Instr> bodyInstrSet = new HashSet<>();
        for (Instr instr : body.getInstrList()) {
            bodyInstrSet.add(instr);
            if (instr instanceof PhiInstr phi) {
                if (phi.getIrType() != IrBaseType.INT32 || phi.getIncomingCount() != 2) return false;
                phis.add(phi);
            } else if (instr instanceof AluInstr alu) {
                AluInstr.AluType op = alu.getAluOp();
                if (op != AluInstr.AluType.ADD && op != AluInstr.AluType.SUB
                        && op != AluInstr.AluType.MUL && op != AluInstr.AluType.SHL) return false;
            } else if (instr != info.exitCmp && instr != body.getTerminator()) {
                return false;
            }
        }
        if (phis.isEmpty() || phis.size() > MAX_PHIS) return false;

        Map<IrValue, Integer> basisIdx = new LinkedHashMap<>();
        List<IrValue> initValues = new ArrayList<>(), latchValues = new ArrayList<>();
        for (PhiInstr phi : phis) {
            IrValue init = phi.getIncomingValueForBlock(outsidePred), latch = phi.getIncomingValueForBlock(body);
            if (init == null || latch == null || (init instanceof Instr ii && bodyInstrSet.contains(ii))) return false;
            basisIdx.put(phi, basisIdx.size());
            initValues.add(init);
            latchValues.add(latch);
        }

        for (Instr instr : body.getInstrList()) {
            if (!(instr instanceof AluInstr alu)) continue;
            for (IrValue op : List.of(alu.getValueL(), alu.getValueR())) {
                if (OptUtil.getConstInt(op) == null && !(op instanceof Instr oi && bodyInstrSet.contains(oi)) && !basisIdx.containsKey(op)) {
                    if (op.getIrType() != IrBaseType.INT32) return false;
                    basisIdx.put(op, basisIdx.size());
                    initValues.add(op);
                }
            }
        }
        if (basisIdx.size() > MAX_BASIS) return false;

        /*
        Part2:构造转移矩阵 M 并展开所有逃逸值
         */
        int dim = basisIdx.size() + 1;
        int[][] matrix = new int[dim][dim];
        for (int i = 0; i < phis.size(); i++) {
            int[] row = buildAffineRow(latchValues.get(i), basisIdx, bodyInstrSet, dim, 16);
            if (row == null) return false;
            matrix[i] = row;
        }
        for (int i = phis.size(); i < dim; i++) matrix[i][i] = 1;

        List<Instr> escaped = new ArrayList<>();
        Map<Instr, int[]> escapedRows = new LinkedHashMap<>();
        for (Instr instr : body.getInstrList()) {
            if (instr.isTerminator()) continue;
            boolean hasOut = false;
            for (IrUse use : instr.getUseList()) {
                if (use.getUser() instanceof Instr u && u.getInBasicBlock() != body) { hasOut = true; break; }
            }
            if (hasOut) {
                int[] row = buildAffineRow(instr, basisIdx, bodyInstrSet, dim, 16);
                if (row == null) return false;
                escaped.add(instr);
                escapedRows.put(instr, row);
            }
        }

        /*
        Part3:矩阵快速幂 M^(N-1) 并在 preheader 发射闭合表达式
         */
        int[][] matPowNm1 = matrixPower(matrix, tripCount - 1);
        IrBasicBlock dedicatedPre = LoopAnalysis.ensurePreheader(loop, function, cfg);
        Map<Instr, IrValue> replacements = new LinkedHashMap<>();
        for (Instr esc : escaped) {
            int[] combinedRow = mulRowMatrix(escapedRows.get(esc), matPowNm1);
            replacements.put(esc, emitLinearCombination(combinedRow, initValues, dedicatedPre));
        }
        LoopInductionOptPass.bypassLoop(body, dedicatedPre, exitBlock, replacements);
        return true;
    }

    private static int[] buildAffineRow(IrValue val, Map<IrValue, Integer> basisIdx, Set<Instr> bodyInstrSet, int dim, int depth) {
        int[] row = new int[dim];
        Integer idx = basisIdx.get(val);
        if (idx != null) { row[idx] = 1; return row; }
        Integer c = OptUtil.getConstInt(val);
        if (c != null) { row[dim - 1] = c; return row; }
        if (depth <= 0 || !(val instanceof AluInstr alu) || !bodyInstrSet.contains(alu)) return null;

        int[] l = buildAffineRow(alu.getValueL(), basisIdx, bodyInstrSet, dim, depth - 1);
        int[] r = buildAffineRow(alu.getValueR(), basisIdx, bodyInstrSet, dim, depth - 1);
        if (l == null || r == null) return null;

        switch (alu.getAluOp()) {
            case ADD -> { for (int i = 0; i < dim; i++) row[i] = l[i] + r[i]; return row; }
            case SUB -> { for (int i = 0; i < dim; i++) row[i] = l[i] - r[i]; return row; }
            case MUL -> {
                boolean lConst = isPureConstRow(l), rConst = isPureConstRow(r);
                if (!lConst && !rConst) return null;
                int factor = lConst ? l[dim - 1] : r[dim - 1];
                int[] vec = lConst ? r : l;
                for (int i = 0; i < dim; i++) row[i] = vec[i] * factor;
                return row;
            }
            case SHL -> {
                if (!isPureConstRow(r)) return null;
                int factor = 1 << (r[dim - 1] & 31);
                for (int i = 0; i < dim; i++) row[i] = l[i] * factor;
                return row;
            }
            default -> { return null; }
        }
    }

    private static boolean isPureConstRow(int[] row) {
        for (int i = 0; i < row.length - 1; i++) if (row[i] != 0) return false;
        return true;
    }

    private static int[][] matrixPower(int[][] base, long exp) {
        int n = base.length;
        int[][] res = new int[n][n], cur = new int[n][n];
        for (int i = 0; i < n; i++) {
            res[i][i] = 1;
            System.arraycopy(base[i], 0, cur[i], 0, n);
        }
        for (long e = exp; e > 0; e >>>= 1) {
            if ((e & 1L) != 0) res = matMul(res, cur);
            if (e > 1) cur = matMul(cur, cur);
        }
        return res;
    }

    private static int[][] matMul(int[][] a, int[][] b) {
        int n = a.length;
        int[][] r = new int[n][n];
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                int aik = a[i][k];
                if (aik == 0) continue;
                for (int j = 0; j < n; j++) r[i][j] += aik * b[k][j];
            }
        }
        return r;
    }

    private static int[] mulRowMatrix(int[] row, int[][] m) {
        int n = row.length;
        int[] res = new int[n];
        for (int k = 0; k < n; k++) {
            int rk = row[k];
            if (rk == 0) continue;
            for (int j = 0; j < n; j++) res[j] += rk * m[k][j];
        }
        return res;
    }

    private static IrValue emitLinearCombination(int[] row, List<IrValue> initValues, IrBasicBlock pre) {
        int constSum = row[row.length - 1];
        IrValue acc = null;
        for (int j = 0; j < initValues.size(); j++) {
            int coeff = row[j];
            if (coeff == 0) continue;
            IrValue init = initValues.get(j);
            Integer cInit = OptUtil.getConstInt(init);
            if (cInit != null) { constSum += coeff * cInit; continue; }

            IrValue term = init;
            if (coeff != 1) {
                AluInstr mul = new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.MUL, init, new IrConstantInt(coeff));
                pre.addInstrBeforeTerminator(mul);
                term = mul;
            }
            if (acc == null) {
                acc = term;
            } else {
                AluInstr add = new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.ADD, acc, term);
                pre.addInstrBeforeTerminator(add);
                acc = add;
            }
        }
        if (acc == null) return new IrConstantInt(constSum);
        if (constSum != 0) {
            AluInstr addC = new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.ADD, acc, new IrConstantInt(constSum));
            pre.addInstrBeforeTerminator(addC);
            return addC;
        }
        return acc;
    }

    private static Long computeExactConstTrips(int init, int bound, int step, CompareInstr.CompareOp op) {
        if (op == CompareInstr.CompareOp.NE) {
            if (step != 1 && step != -1) return null;
            long trips = Integer.toUnsignedLong(step == 1 ? (bound - init) : (init - bound));
            return trips == 0 ? (1L << 32) : trips;
        }
        long s = step;
        boolean isInc = s > 0;
        boolean validInc = isInc && (op == CompareInstr.CompareOp.SLT || op == CompareInstr.CompareOp.SLE);
        boolean validDec = !isInc && (op == CompareInstr.CompareOp.SGT || op == CompareInstr.CompareOp.SGE);
        if (!validInc && !validDec) return null;

        boolean inc = op == CompareInstr.CompareOp.SLE || op == CompareInstr.CompareOp.SGE;
        long absS = Math.abs(s);
        long diff = isInc ? ((long) bound - (long) init) : ((long) init - (long) bound);
        long tc = inc ? (diff < 0 ? 1 : (diff / absS) + 1) : (diff <= 0 ? 1 : ((diff - 1) / absS) + 1);
        long finalIv = (long) init + tc * s;
        return (tc >= 1 && finalIv >= Integer.MIN_VALUE && finalIv <= Integer.MAX_VALUE) ? tc : null;
    }
}
