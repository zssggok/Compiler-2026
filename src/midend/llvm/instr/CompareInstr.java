package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsCompare;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

import java.util.Locale;

public class CompareInstr extends Instr {

    public enum CompareOp {
        //== != > >= < <=
        EQ,
        NE,
        SGT,
        SGE,
        SLT,
        SLE
    }

    private final CompareOp compareOp;

    public CompareInstr(String irName, CompareOp op, IrValue valueL, IrValue valueR) {
        super(IrBaseType.INT1, irName);

        this.compareOp = op;

        this.addUseValue(valueL);
        this.addUseValue(valueR);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        String predicate = compareOp.name().toLowerCase(Locale.ROOT);
        //eg: %v0 = icmp slt i32 3, 5
        return irName + " = icmp " + predicate + " i32 " + getValueL().getIrName() + ", " + getValueR().getIrName();
    }

    /*
    Part2:生成Mips
     */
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

    /*
    Part3:基础读取接口
     */
    public CompareOp getCompareOp() {
        return compareOp;
    }

    public IrValue getValueL() {
        return useValueList.get(0);
    }

    public IrValue getValueR() {
        return useValueList.get(1);
    }
}