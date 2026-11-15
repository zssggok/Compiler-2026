package midend.llvm.instr;

import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

public class StoreInstr extends Instr {

    public StoreInstr(IrValue value, IrValue pointer) {
        super(IrBaseType.VOID, null);
        this.addUseValue(value);
        this.addUseValue(pointer);
    }

    public IrValue getValue() {
        return useValueList.get(0);
    }

    public IrValue getPointer() {
        return useValueList.get(1);
    }

    @Override
    public String toString() {
        IrValue value = getValue();
        IrValue pointer = getPointer();
        //eg: store i32 10, i32* %v0
        return "store " + value.getIrType() + " " + value.getIrName() + ", " + pointer.getIrType() + " " + pointer.getIrName();
    }
}