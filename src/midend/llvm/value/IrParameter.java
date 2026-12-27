package midend.llvm.value;

import midend.llvm.type.IrType;

public class IrParameter extends IrValue {
    //形参类型
    public IrParameter(IrType irType, String irName) {
        super(irType, irName);
    }

    @Override
    public String toString() {
        return irType + " " + irName;
    }
}