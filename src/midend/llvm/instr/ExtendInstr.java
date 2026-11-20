package midend.llvm.instr;

import backend.mips.Register;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

public class ExtendInstr extends Instr {

    public ExtendInstr(String irName, IrValue originValue, IrType targetType) {
        super(targetType, irName);
        this.addUseValue(originValue);
    }

    public IrValue getOriginValue() {
        return useValueList.get(0);
    }

    @Override
    public String toString() {
        IrValue originValue = getOriginValue();
        //eg: %v0 = zext i8 255 to i32
        return irName + " = zext "  + originValue.getIrType() + " " + originValue.getIrName() + " to " + irType;
    }

    @Override
    public void toMips() {
        //原值已经以高位为零的形式保存
        loadValueToRegister(getOriginValue(), Register.T0);

        //保存结果
        saveRegisterResult(this, Register.T0);
    }
}