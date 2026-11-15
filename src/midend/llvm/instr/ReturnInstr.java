package midend.llvm.instr;

import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

public class ReturnInstr extends Instr {

    public ReturnInstr(IrValue returnValue) {
        super(IrBaseType.VOID, null);

        if (returnValue != null) {
            this.addUseValue(returnValue);
        }
    }

    public IrValue getReturnValue() {
        return useValueList.isEmpty() ? null : useValueList.get(0);
    }

    @Override
    public String toString() {
        IrValue returnValue = getReturnValue();

        if (returnValue == null) {
            return "ret void";
        } else {
            return "ret " + returnValue.getIrType() + " " + returnValue.getIrName();
        }
    }
}