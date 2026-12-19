package optimize.midend;

import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstantChar;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import optimize.OptUtil;
import optimize.analysis.CfgAnalysis;

import java.util.*;

//ALU算术与位运算化简：常数传播与常数折叠
public class ConstantFoldPass {

    public static boolean runOnFunction(IrFunction function) {
        CfgAnalysis cfg = new CfgAnalysis(function);
        boolean changed = false;
        for (IrBasicBlock bb : cfg.getRpoBlocks()) {
            for (Instr instr : new ArrayList<>(bb.getInstrList())) {
                if (instr.getInBasicBlock() == null)
                    continue;
                if (instr instanceof AluInstr alu)
                    changed |= simplifyAlu(alu, bb);
                else if (instr instanceof CompareInstr cmp)
                    changed |= simplifyCompare(cmp);
                else if (instr instanceof ExtendInstr ext)
                    changed |= simplifyExtend(ext);
                else if (instr instanceof TruncInstr trunc)
                    changed |= simplifyTrunc(trunc);
            }
        }
        return changed;
    }

    /*
     * Part1:ALU 常量折叠、代数恒等式与线性加减展平
     */
    private static boolean simplifyAlu(AluInstr alu, IrBasicBlock bb) {
        IrValue lhs = alu.getValueL(), rhs = alu.getValueR();
        AluInstr.AluType op = alu.getAluOp();
        Integer cL = OptUtil.getConstInt(lhs), cR = OptUtil.getConstInt(rhs);

        if (cL != null && cR != null) {
            Integer res = evalAlu(op, cL, cR);
            if (res != null) {
                alu.replaceAllUsesWith(new IrConstantInt(res));
                alu.eraseFromParent();
                return true;
            }
        }

        // 可交换运算将常量规范化到右操作数
        if (OptUtil.isCommutative(op) && cL != null && cR == null) {
            alu.setOperand(0, rhs);
            alu.setOperand(1, lhs);
            lhs = alu.getValueL();
            rhs = alu.getValueR();
            cL = null;
            cR = OptUtil.getConstInt(rhs);
        }

        IrValue repl = null;
        switch (op) {
            case ADD -> {
                if (cR != null && cR == 0)
                    repl = lhs;
            }
            case SUB -> {
                if (cR != null && cR == 0)
                    repl = lhs;
                else if (lhs == rhs)
                    repl = new IrConstantInt(0);
            }
            case MUL -> {
                if (cR != null && cR == 0)
                    repl = new IrConstantInt(0);
                else if (cR != null && cR == 1)
                    repl = lhs;
                else if (cR != null && cR == -1) {
                    replaceWithNewInstr(alu,
                            new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.SUB, new IrConstantInt(0), lhs),
                            bb);
                    return true;
                } else if (cR != null && cR > 0 && (cR & (cR - 1)) == 0) {
                    int shift = Integer.numberOfTrailingZeros(cR);
                    replaceWithNewInstr(alu, new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.SHL, lhs,
                            new IrConstantInt(shift)), bb);
                    return true;
                } else if (cR != null && lhs instanceof AluInstr inMul && inMul.getAluOp() == AluInstr.AluType.MUL
                        && OptUtil.getConstInt(inMul.getValueR()) != null) {
                    int combined = OptUtil.getConstInt(inMul.getValueR()) * cR;
                    replaceWithNewInstr(alu, new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.MUL,
                            inMul.getValueL(), new IrConstantInt(combined)), bb);
                    return true;
                }
            }
            case SDIV -> {
                if (cR != null && cR == 1)
                    repl = lhs;
                else if (cR != null && cR == -1) {
                    replaceWithNewInstr(alu,
                            new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.SUB, new IrConstantInt(0), lhs),
                            bb);
                    return true;
                } else if (cL != null && cL == 0)
                    repl = new IrConstantInt(0);
                else if (lhs == rhs)
                    repl = new IrConstantInt(1);
            }
            case SREM -> {
                if ((cR != null && (cR == 1 || cR == -1)) || (cL != null && cL == 0) || lhs == rhs) {
                    repl = new IrConstantInt(0);
                }
            }
            case AND -> {
                if (cR != null && cR == 0)
                    repl = new IrConstantInt(0);
                else if ((cR != null && cR == -1) || lhs == rhs)
                    repl = lhs;
            }
            case OR -> {
                if ((cR != null && cR == 0) || lhs == rhs)
                    repl = lhs;
                else if (cR != null && cR == -1)
                    repl = new IrConstantInt(-1);
            }
            case XOR -> {
                if (cR != null && cR == 0)
                    repl = lhs;
                else if (lhs == rhs)
                    repl = new IrConstantInt(0);
            }
            case SHL, LSHR, ASHR -> {
                if (cR != null && (cR & 31) == 0)
                    repl = lhs;
                else if (cL != null && cL == 0)
                    repl = new IrConstantInt(0);
            }
        }

        if (repl != null) {
            alu.replaceAllUsesWith(repl);
            alu.eraseFromParent();
            return true;
        }
        if (op == AluInstr.AluType.ADD || op == AluInstr.AluType.SUB) {
            return trySimplifyLinearAddSub(alu, bb);
        }
        return false;
    }

    // 加减链线性展平与同类项抵消（如 n + m - n - m -> 0、(x + c1) + c2 -> x + (c1 + c2)）
    private static boolean trySimplifyLinearAddSub(AluInstr root, IrBasicBlock bb) {
        if (!isAddOrSub(root.getValueL()) && !isAddOrSub(root.getValueR()))
            return false;

        LinkedHashMap<IrValue, Integer> coeffs = new LinkedHashMap<>();
        int[] constBox = { 0 }, nodesVisited = { 0 };
        flattenAddSub(root, 1, coeffs, constBox, nodesVisited, 0);
        coeffs.entrySet().removeIf(e -> e.getValue() == 0);
        int c = constBox[0];

        if (coeffs.isEmpty()) {
            root.replaceAllUsesWith(new IrConstantInt(c));
            root.eraseFromParent();
            return true;
        }
        if (coeffs.size() == 1) {
            Map.Entry<IrValue, Integer> only = coeffs.entrySet().iterator().next();
            IrValue v = only.getKey();
            int k = only.getValue();
            if (k == 1 && c == 0) {
                root.replaceAllUsesWith(v);
                root.eraseFromParent();
                return true;
            }
            if (k == 1 && !(root.getAluOp() == AluInstr.AluType.ADD && root.getValueL() == v
                    && Integer.valueOf(c).equals(OptUtil.getConstInt(root.getValueR())))) {
                replaceWithNewInstr(root,
                        new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.ADD, v, new IrConstantInt(c)), bb);
                return true;
            }
            if (k == -1 && !(root.getAluOp() == AluInstr.AluType.SUB && root.getValueR() == v
                    && Integer.valueOf(c).equals(OptUtil.getConstInt(root.getValueL())))) {
                replaceWithNewInstr(root,
                        new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.SUB, new IrConstantInt(c), v), bb);
                return true;
            }
            if (k == 2 && c == 0) {
                replaceWithNewInstr(root,
                        new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.SHL, v, new IrConstantInt(1)), bb);
                return true;
            }
        }
        if (coeffs.size() == 2 && c == 0 && nodesVisited[0] >= 3) {
            Iterator<Map.Entry<IrValue, Integer>> it = coeffs.entrySet().iterator();
            Map.Entry<IrValue, Integer> e1 = it.next(), e2 = it.next();
            int k1 = e1.getValue(), k2 = e2.getValue();
            if (k1 == 1 && k2 == 1) {
                replaceWithNewInstr(root,
                        new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.ADD, e1.getKey(), e2.getKey()), bb);
                return true;
            }
            if (k1 == 1 && k2 == -1) {
                replaceWithNewInstr(root,
                        new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.SUB, e1.getKey(), e2.getKey()), bb);
                return true;
            }
            if (k1 == -1 && k2 == 1) {
                replaceWithNewInstr(root,
                        new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.SUB, e2.getKey(), e1.getKey()), bb);
                return true;
            }
        }
        return false;
    }

    private static void flattenAddSub(IrValue val, int sign, LinkedHashMap<IrValue, Integer> coeffs,
            int[] constBox, int[] nodesVisited, int depth) {
        Integer c = OptUtil.getConstInt(val);
        if (c != null) {
            constBox[0] += sign * c;
            return;
        }
        if (depth < 8 && val instanceof AluInstr alu && alu.getInBasicBlock() != null
                && alu.getUseValueList().size() >= 2 && isAddOrSub(alu)) {
            nodesVisited[0]++;
            flattenAddSub(alu.getValueL(), sign, coeffs, constBox, nodesVisited, depth + 1);
            flattenAddSub(alu.getValueR(), alu.getAluOp() == AluInstr.AluType.ADD ? sign : -sign, coeffs, constBox,
                    nodesVisited, depth + 1);
            return;
        }
        coeffs.merge(val, sign, Integer::sum);
    }

    private static boolean isAddOrSub(IrValue val) {
        return val instanceof AluInstr alu
                && (alu.getAluOp() == AluInstr.AluType.ADD || alu.getAluOp() == AluInstr.AluType.SUB);
    }

    /*
     * Part2:Compare / Extend / Trunc 化简
     */
    private static boolean simplifyCompare(CompareInstr cmp) {
        IrValue lhs = cmp.getValueL(), rhs = cmp.getValueR();
        Integer cL = OptUtil.getConstInt(lhs), cR = OptUtil.getConstInt(rhs);

        if (cL != null && cR != null) {
            boolean res = switch (cmp.getCompareOp()) {
                case EQ -> cL.intValue() == cR.intValue();
                case NE -> cL.intValue() != cR.intValue();
                case SGT -> cL > cR;
                case SGE -> cL >= cR;
                case SLT -> cL < cR;
                case SLE -> cL <= cR;
            };
            cmp.replaceAllUsesWith(new IrConstantInt(res ? 1 : 0));
            cmp.eraseFromParent();
            return true;
        }
        if (lhs == rhs) {
            boolean res = cmp.getCompareOp() == CompareInstr.CompareOp.EQ
                    || cmp.getCompareOp() == CompareInstr.CompareOp.SGE
                    || cmp.getCompareOp() == CompareInstr.CompareOp.SLE;
            cmp.replaceAllUsesWith(new IrConstantInt(res ? 1 : 0));
            cmp.eraseFromParent();
            return true;
        }
        if (lhs instanceof ExtendInstr ext && ext.getOriginValue().getIrType() == IrBaseType.INT1
                && cR != null && cR == 0 && cmp.getCompareOp() == CompareInstr.CompareOp.NE) {
            cmp.replaceAllUsesWith(ext.getOriginValue());
            cmp.eraseFromParent();
            return true;
        }

        // (x % 2^k) == 0 / != 0 <==> (x & (2^k - 1)) == 0 / != 0（补码下对正负零均精确）
        if ((cmp.getCompareOp() == CompareInstr.CompareOp.EQ || cmp.getCompareOp() == CompareInstr.CompareOp.NE)
                && cR != null && cR == 0 && lhs instanceof AluInstr rem && rem.getAluOp() == AluInstr.AluType.SREM) {
            Integer mod = OptUtil.getConstInt(rem.getValueR());
            if (mod != null && mod > 1 && (mod & (mod - 1)) == 0 && cmp.getInBasicBlock() != null) {
                IrBasicBlock bb = cmp.getInBasicBlock();
                int idx = bb.getInstrList().indexOf(cmp);
                if (idx >= 0) {
                    AluInstr maskInstr = new AluInstr(IrBuilder.nextOptVarName(), AluInstr.AluType.AND,
                            rem.getValueL(), new IrConstantInt(mod - 1));
                    bb.addInstrAt(idx, maskInstr);
                    cmp.setOperand(0, maskInstr);
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean simplifyExtend(ExtendInstr ext) {
        IrValue orig = ext.getOriginValue();
        Integer c = OptUtil.getConstInt(orig);
        if (c != null && ext.getIrType() == IrBaseType.INT32) {
            int masked = orig.getIrType() == IrBaseType.INT8 ? (c & 0xFF)
                    : (orig.getIrType() == IrBaseType.INT1 ? (c & 1) : c);
            ext.replaceAllUsesWith(new IrConstantInt(masked));
            ext.eraseFromParent();
            return true;
        }
        if (orig.getIrType() == ext.getIrType()) {
            ext.replaceAllUsesWith(orig);
            ext.eraseFromParent();
            return true;
        }
        return false;
    }

    private static boolean simplifyTrunc(TruncInstr trunc) {
        IrValue orig = trunc.getOriginValue();
        Integer c = OptUtil.getConstInt(orig);
        if (c != null) {
            if (trunc.getIrType() == IrBaseType.INT8) {
                trunc.replaceAllUsesWith(new IrConstantChar(c & 0xFF));
                trunc.eraseFromParent();
                return true;
            }
            if (trunc.getIrType() == IrBaseType.INT1) {
                trunc.replaceAllUsesWith(new IrConstantInt(c & 1));
                trunc.eraseFromParent();
                return true;
            }
        }
        if (orig instanceof ExtendInstr ext && ext.getOriginValue().getIrType() == trunc.getIrType()) {
            trunc.replaceAllUsesWith(ext.getOriginValue());
            trunc.eraseFromParent();
            return true;
        }
        if (orig.getIrType() == trunc.getIrType()) {
            trunc.replaceAllUsesWith(orig);
            trunc.eraseFromParent();
            return true;
        }
        return false;
    }

    private static void replaceWithNewInstr(Instr oldInstr, Instr newInstr, IrBasicBlock bb) {
        int idx = bb.getInstrList().indexOf(oldInstr);
        if (idx >= 0)
            bb.addInstrAt(idx, newInstr);
        else
            bb.addInstrBeforeTerminator(newInstr);
        oldInstr.replaceAllUsesWith(newInstr);
        oldInstr.eraseFromParent();
    }

    public static Integer getConstInt(IrValue val) {
        return OptUtil.getConstInt(val);
    }

    public static boolean isCommutative(AluInstr.AluType op) {
        return OptUtil.isCommutative(op);
    }

    public static Integer evalAlu(AluInstr.AluType op, int a, int b) {
        return switch (op) {
            case ADD -> a + b;
            case SUB -> a - b;
            case MUL -> a * b;
            case SDIV -> b == 0 ? null : a / b;
            case SREM -> b == 0 ? null : a % b;
            case AND -> a & b;
            case OR -> a | b;
            case XOR -> a ^ b;
            case SHL -> a << (b & 31);
            case LSHR -> a >>> (b & 31);
            case ASHR -> a >> (b & 31);
        };
    }
}
