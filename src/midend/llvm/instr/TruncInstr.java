package midend.llvm.instr;

import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

public class TruncInstr extends Instr {

    public TruncInstr(String irName, IrValue originValue, IrType targetType) {
        super(targetType, irName);
        this.addUseValue(originValue);
    }

    public IrValue getOriginValue() {
        return useValueList.get(0);
    }

    @Override
    public String toString() {
        IrValue originValue = getOriginValue();
        //eg: %v1 = trunc i32 300 to i8
        return irName + " = trunc " + originValue.getIrType() + " " + originValue.getIrName() + " to " + irType;
    }
}