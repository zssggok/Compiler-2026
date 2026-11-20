package midend.llvm.constant;

import backend.mips.assembly.data.MipsAlign;
import backend.mips.assembly.data.MipsWord;
import midend.llvm.type.IrBaseType;

public class IrConstantInt extends IrConstant {
    private final int value;

    public IrConstantInt(int value) {
        super(IrBaseType.INT32, String.valueOf(value));
        this.value = value;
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
        new MipsAlign(2);
        new MipsWord(label, value);
    }
}