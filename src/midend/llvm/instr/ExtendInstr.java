package midend.llvm.instr;

import backend.mips.Register;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

public class ExtendInstr extends Instr {

    public ExtendInstr(String irName, IrValue originValue, IrType targetType) {
        super(targetType, irName);
        this.addUseValue(originValue);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        IrValue originValue = getOriginValue();
        //eg: %v0 = zext i8 255 to i32
        return irName + " = zext "  + originValue.getIrType() + " " + originValue.getIrName() + " to " + irType;
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        //原值已经以高位为零的形式保存
        loadValueToRegister(getOriginValue(), Register.T0);

        //保存结果
        saveRegisterResult(this, Register.T0);
    }

    /*
    Part3:基础读取接口
     */
    public IrValue getOriginValue() {
        return useValueList.get(0);
    }
}