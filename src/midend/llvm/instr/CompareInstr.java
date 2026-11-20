package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsCompare;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

import java.util.Locale;

public class CompareInstr extends Instr {

    public enum CompareOp {
        EQ,
        NE,
        SGT,
        SGE,
        SLT,
        SLE
    }

    private final CompareOp compareOp;

    public CompareInstr(String irName, String op, IrValue valueL, IrValue valueR) {
        super(IrBaseType.INT1, irName);

        this.compareOp = selectOp(op);

        this.addUseValue(valueL);
        this.addUseValue(valueR);
    }

    private CompareOp selectOp(String op) {
        if (op.equals("==")) {
            return CompareOp.EQ;
        } else if (op.equals("!=")) {
            return CompareOp.NE;
        } else if (op.equals(">")) {
            return CompareOp.SGT;
        } else if (op.equals(">=")) {
            return CompareOp.SGE;
        } else if (op.equals("<")) {
            return CompareOp.SLT;
        } else if (op.equals("<=")) {
            return CompareOp.SLE;
        } else {
            throw new IllegalArgumentException("非法的比较符: " + op);
        }
    }

    public CompareOp getCompareOp() {
        return compareOp;
    }

    public IrValue getValueL() {
        return useValueList.get(0);
    }

    public IrValue getValueR() {
        return useValueList.get(1);
    }

    @Override
    public String toString() {
        String predicate = compareOp.name().toLowerCase(Locale.ROOT);
        //eg: %v0 = icmp slt i32 3, 5
        return irName + " = icmp " + predicate + " i32 " + getValueL().getIrName() + ", " + getValueR().getIrName();
    }

    @Override
    public void toMips() {
        // 加载左右操作数
        loadValueToRegister(getValueL(), Register.T0);
        loadValueToRegister(getValueR(), Register.T1);

        // 将 LLVM 比较种类映射到 MIPS 比较种类
        MipsCompare.CompareType compareType = switch (compareOp) {
            case EQ -> MipsCompare.CompareType.EQ;
            case NE -> MipsCompare.CompareType.NE;
            case SGT -> MipsCompare.CompareType.GT;
            case SGE -> MipsCompare.CompareType.GE;
            case SLT -> MipsCompare.CompareType.LT;
            case SLE -> MipsCompare.CompareType.LE;
        };

        //比较结果为 0 或 1
        new MipsCompare(compareType, Register.T2, Register.T0, Register.T1);

        //保存当前指令的结果
        saveRegisterResult(this, Register.T2);
    }
}