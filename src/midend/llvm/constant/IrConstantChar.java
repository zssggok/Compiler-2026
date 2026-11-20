package midend.llvm.constant;

import backend.mips.assembly.data.MipsByte;
import midend.llvm.type.IrBaseType;

public class IrConstantChar extends IrConstant {
    private final int value;

    public IrConstantChar(int value) {
        super(IrBaseType.INT8, String.valueOf(value & 0xFF));
        this.value = value & 0xFF;
    }

    public int getValue() {
        return value;
    }

    @Override
    public String toString() {
        return irType + " " + value;
    }

    @Override
    public void mipsDeclare(String label) {
        new MipsByte(label, value);
    }
}