package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsJump;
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

    @Override
    public void toMips() {
        IrValue returnValue = getReturnValue();

        if (returnValue != null) {
            loadValueToRegister(returnValue, Register.V0);
        }

        new MipsJump(MipsJump.JumpType.JR, Register.RA);
    }
}