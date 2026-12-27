package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

public class TruncInstr extends Instr {

    public TruncInstr(String irName, IrValue originValue, IrType targetType) {
        super(targetType, irName);
        this.addUseValue(originValue);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        IrValue originValue = getOriginValue();
        //eg: %v1 = trunc i32 300 to i8
        return irName + " = trunc " + originValue.getIrType() + " " + originValue.getIrName() + " to " + irType;
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        //原始整数
        loadValueToRegister(getOriginValue(), Register.T0);

        //类型转换i32 → i8
        new MipsAlu(MipsAlu.AluType.ANDI, Register.T0, Register.T0, 255);

        //截断后的结果
        saveRegisterResult(this, Register.T0);
    }

    /*
    Part3:基础读取接口
     */
    public IrValue getOriginValue() {
        return useValueList.get(0);
    }
}