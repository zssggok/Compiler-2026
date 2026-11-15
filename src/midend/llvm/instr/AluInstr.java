package midend.llvm.instr;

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
        OR
    }

    private final AluType aluOp;

    public AluInstr(String irName, String op, IrValue valueL, IrValue valueR) {
        super(IrBaseType.INT32, irName);

        aluOp = selectOp(op);

        this.addUseValue(valueL);
        this.addUseValue(valueR);
    }

    private AluType selectOp(String op) {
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
}