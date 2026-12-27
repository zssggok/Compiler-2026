package midend.llvm.value;

import midend.llvm.constant.IrConstant;
import midend.llvm.type.IrPointerType;

public class IrGlobalValue extends IrValue {
    //全局变量 + static + 全局常量
    private final IrConstant initialValue;

    public IrGlobalValue(String irName, IrConstant initialValue) {
        super(new IrPointerType(initialValue.getIrType()), irName);
        this.initialValue = initialValue;
    }

    public IrConstant getInitialValue() {
        return initialValue;
    }

    @Override
    public String toString() {
        return irName + " = dso_local global " + initialValue;
    }

    @Override
    public void toMips() {
        initialValue.mipsDeclare(getMipsLabel());
    }
}