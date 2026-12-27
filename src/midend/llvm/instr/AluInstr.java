package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsMdu;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

import java.util.Locale;

public class AluInstr extends Instr {

    public enum AluType {
        //算术:+ - * / %
        ADD,
        SUB,
        MUL,
        SDIV,
        SREM,
        //位运算:&& || ^
        AND,
        OR,
        XOR,
        //移位:<< >>>(逻辑，补符号) >>(算术，补0)
        SHL,
        LSHR,
        ASHR
    }

    private final AluType aluOp;

    public AluInstr(String irName, AluType aluOp, IrValue valueL, IrValue valueR) {
        super(IrBaseType.INT32, irName);
        this.aluOp = aluOp;
        this.addUseValue(valueL);
        this.addUseValue(valueR);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        String opcode = aluOp.name().toLowerCase(Locale.ROOT);
        //eg:%v0 = add i32 3, 4
        return irName + " = " + opcode + " " + irType + " " + getValueL().getIrName() + ", " + getValueR().getIrName();
    }

    /*
    Part2:生成Mips
     */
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

            case SHL -> new MipsAlu(MipsAlu.AluType.SLLV, Register.T2, Register.T0, Register.T1);

            case LSHR -> new MipsAlu(MipsAlu.AluType.SRLV, Register.T2, Register.T0, Register.T1);

            case ASHR -> new MipsAlu(MipsAlu.AluType.SRAV, Register.T2, Register.T0, Register.T1);
        }

        //保存当前指令产生的结果
        saveRegisterResult(this, Register.T2);
    }

    /*
    Part3:基础读取接口
     */
    public AluType getAluOp() {
        return aluOp;
    }

    public IrValue getValueL() {
        return useValueList.get(0);
    }

    public IrValue getValueR() {
        return useValueList.get(1);
    }
}
