package midend.llvm.instr;

import midend.llvm.type.IrPointerType;
import midend.llvm.value.IrValue;

public class LoadInstr extends Instr {

    public LoadInstr(String irName, IrValue pointer) {
        super(((IrPointerType) pointer.getIrType()).getTargetType(), irName);
        this.addUseValue(pointer);
    }

    public IrValue getPointer() {
        return useValueList.get(0);
    }

    @Override
    public String toString() {
        IrValue pointer = getPointer();
        //eg: %v2 = load i32, i32* %v0
        return irName + " = load " + irType + ", " + pointer.getIrType() + " " + pointer.getIrName();
    }
}