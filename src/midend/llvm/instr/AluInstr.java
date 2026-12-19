package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsMdu;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

import java.util.Locale;

public class AluInstr extends Instr {

    public enum AluType {
        ADD,
        SUB,
        MUL,
        SDIV,
        SREM,
        AND,
        OR,
        XOR,
        SHL,
        LSHR,
        ASHR
    }

    private final AluType aluOp;

    public AluInstr(String irName, String op, IrValue valueL, IrValue valueR) {
        this(irName, selectOp(op), valueL, valueR);
    }

    public AluInstr(String irName, AluType aluOp, IrValue valueL, IrValue valueR) {
        super(IrBaseType.INT32, irName);
        this.aluOp = aluOp;
        this.addUseValue(valueL);
        this.addUseValue(valueR);
    }

    private static AluType selectOp(String op) {
        if (op.equals("+")) {
            return AluType.ADD;
        } else if (op.equals("-")) {
            return AluType.SUB;
        } else if (op.equals("*")) {
            return AluType.MUL;
        } else if (op.equals("/")) {
            return AluType.SDIV;
        } else if (op.equals("%")) {
            return AluType.SREM;
        } else if (op.equals("||")) {
            return  AluType.OR;
        } else if(op.equals("&&")) {
            return AluType.AND;
        } else {
            throw new IllegalArgumentException("非法的操作符: " + op);
        }
    }

    public AluType getAluOp() {
        return aluOp;
    }

    public IrValue getValueL() {
        return useValueList.get(0);
    }

    public IrValue getValueR() {
        return useValueList.get(1);
    }

    @Override
    public String toString() {
        String opcode = aluOp.name().toLowerCase(Locale.ROOT);
        //eg:%v0 = add i32 3, 4
        return irName + " = " + opcode + " " + irType + " " + getValueL().getIrName() + ", " + getValueR().getIrName();
    }

    @Override
    public void toMips() {
        //加载左右操作数
        loadValueToRegister(getValueL(), Register.T0);
        loadValueToRegister(getValueR(), Register.T1);

        //执行运算，结果统一放入 T2
        switch (aluOp) {
            case ADD -> new MipsAlu(MipsAlu.AluType.ADDU, Register.T2, Register.T0, Register.T1);

            case SUB -> new MipsAlu(MipsAlu.AluType.SUBU, Register.T2, Register.T0, Register.T1);

            case MUL -> {
                new MipsMdu(MipsMdu.MduType.MULT, Register.T0, Register.T1);
                new MipsMdu(MipsMdu.MduType.MFLO, Register.T2);
            }

            case SDIV -> {
                new MipsMdu(MipsMdu.MduType.DIV, Register.T0, Register.T1);
                new MipsMdu(MipsMdu.MduType.MFLO, Register.T2);
            }

            case SREM -> {
                new MipsMdu(MipsMdu.MduType.DIV, Register.T0, Register.T1);
                new MipsMdu(MipsMdu.MduType.MFHI, Register.T2);
            }

            case AND -> new MipsAlu(MipsAlu.AluType.AND, Register.T2, Register.T0, Register.T1);

            case OR -> new MipsAlu(MipsAlu.AluType.OR, Register.T2, Register.T0, Register.T1);

            case XOR -> new MipsAlu(MipsAlu.AluType.XOR, Register.T2, Register.T0, Register.T1);

            case SHL, LSHR, ASHR -> throw new UnsupportedOperationException("位移指令由优化后端生成");
        }

        //保存当前指令产生的结果
        saveRegisterResult(this, Register.T2);
    }
}