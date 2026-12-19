package optimize;

import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstantChar;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.instr.io.*;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.Map;

public class OptUtil {
    /*
    Part1:常量与值判断
     */
    public static Integer getConstInt(IrValue val) {
        if (val instanceof IrConstantInt ci) return ci.getValue();
        if (val instanceof IrConstantChar cc) return cc.getValue() & 0xFF;
        return null;
    }

    public static boolean sameValue(IrValue a, IrValue b) {
        if (a == b) return true;
        Integer ca = getConstInt(a), cb = getConstInt(b);
        return ca != null && ca.equals(cb);
    }

    public static boolean isSigned16(int v) {
        return v >= -32768 && v <= 32767;
    }

    public static boolean isUnsigned16(int v) {
        return v >= 0 && v <= 65535;
    }

    public static boolean isCommutative(AluInstr.AluType op) {
        return op == AluInstr.AluType.ADD || op == AluInstr.AluType.MUL
                || op == AluInstr.AluType.AND || op == AluInstr.AluType.OR || op == AluInstr.AluType.XOR;
    }

    /*
    Part2:比较符变换
     */
    public static String compareOpToStr(CompareInstr.CompareOp op) {
        return switch (op) {
            case EQ -> "==";
            case NE -> "!=";
            case SGT -> ">";
            case SGE -> ">=";
            case SLT -> "<";
            case SLE -> "<=";
        };
    }

    public static CompareInstr.CompareOp invertCompareOp(CompareInstr.CompareOp op) {
        return switch (op) {
            case EQ -> CompareInstr.CompareOp.NE;
            case NE -> CompareInstr.CompareOp.EQ;
            case SGT -> CompareInstr.CompareOp.SLE;
            case SGE -> CompareInstr.CompareOp.SLT;
            case SLT -> CompareInstr.CompareOp.SGE;
            case SLE -> CompareInstr.CompareOp.SGT;
        };
    }

    public static CompareInstr.CompareOp flipCompareOp(CompareInstr.CompareOp op) {
        return switch (op) {
            case EQ -> CompareInstr.CompareOp.EQ;
            case NE -> CompareInstr.CompareOp.NE;
            case SGT -> CompareInstr.CompareOp.SLT;
            case SGE -> CompareInstr.CompareOp.SLE;
            case SLT -> CompareInstr.CompareOp.SGT;
            case SLE -> CompareInstr.CompareOp.SGE;
        };
    }

    /*
    Part3:通用非Phi指令克隆
     */
    public static Instr cloneInstr(Instr old, Map<IrValue, IrValue> map) {
        if (old instanceof AluInstr alu) {
            return new AluInstr(IrBuilder.nextOptVarName(), alu.getAluOp(),
                    mapVal(alu.getValueL(), map), mapVal(alu.getValueR(), map));
        } else if (old instanceof CompareInstr cmp) {
            return new CompareInstr(IrBuilder.nextOptVarName(), compareOpToStr(cmp.getCompareOp()),
                    mapVal(cmp.getValueL(), map), mapVal(cmp.getValueR(), map));
        } else if (old instanceof LoadInstr load) {
            return new LoadInstr(IrBuilder.nextOptVarName(), mapVal(load.getPointer(), map));
        } else if (old instanceof StoreInstr store) {
            return new StoreInstr(mapVal(store.getValue(), map), mapVal(store.getPointer(), map));
        } else if (old instanceof GepInstr gep) {
            return new GepInstr(IrBuilder.nextOptVarName(), mapVal(gep.getPointer(), map), mapVal(gep.getOffset(), map));
        } else if (old instanceof ExtendInstr ext) {
            return new ExtendInstr(IrBuilder.nextOptVarName(), mapVal(ext.getOriginValue(), map), ext.getIrType());
        } else if (old instanceof TruncInstr trunc) {
            return new TruncInstr(IrBuilder.nextOptVarName(), mapVal(trunc.getOriginValue(), map), trunc.getIrType());
        } else if (old instanceof JumpInstr jump) {
            return new JumpInstr((IrBasicBlock) mapVal(jump.getTargetBlock(), map));
        } else if (old instanceof BranchInstr br) {
            return new BranchInstr(mapVal(br.getCondition(), map),
                    (IrBasicBlock) mapVal(br.getTrueBlock(), map), (IrBasicBlock) mapVal(br.getFalseBlock(), map));
        } else if (old instanceof CallInstr call) {
            ArrayList<IrValue> params = new ArrayList<>();
            for (IrValue p : call.getParamList()) params.add(mapVal(p, map));
            return new CallInstr(IrBuilder.nextOptVarName(), call.getTargetFunction(), params);
        } else if (old instanceof GetIntInstr) {
            return new GetIntInstr(IrBuilder.nextOptVarName());
        } else if (old instanceof GetCharInstr) {
            return new GetCharInstr(IrBuilder.nextOptVarName());
        } else if (old instanceof GetStringInstr gs) {
            return new GetStringInstr(mapVal(gs.getBuffer(), map), mapVal(gs.getMaxLen(), map));
        } else if (old instanceof PrintIntInstr pi) {
            return new PrintIntInstr(mapVal(pi.getPrintValue(), map));
        } else if (old instanceof PrintCharInstr pc) {
            return new PrintCharInstr(mapVal(pc.getPrintValue(), map));
        } else if (old instanceof PrintStringInstr ps) {
            return new PrintStringInstr(mapVal(ps.getPrintValue(), map));
        }
        throw new UnsupportedOperationException("不支持克隆指令：" + old.getClass().getSimpleName());
    }

    public static IrValue mapVal(IrValue v, Map<IrValue, IrValue> map) {
        return map.getOrDefault(v, v);
    }
}
