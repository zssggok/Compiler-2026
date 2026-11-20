package midend.llvm.constant;

import backend.mips.assembly.data.MipsAsciiz;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;

public class IrConstantString extends IrConstant {
    private final String stringValue;

    public IrConstantString(String irName, String stringValue) {
        super(new IrPointerType(new IrArrayType(getStringLength(stringValue), IrBaseType.INT8)), irName);
        this.stringValue = stringValue;
    }

    public String getStringValue() {
        return stringValue;
    }

    private static int getStringLength(String stringValue) {
        return stringValue.replace("\\n", "\n").length() + 1;
    }

    @Override
    public String toString() {
        IrArrayType arrayType = (IrArrayType) ((IrPointerType) irType).getTargetType();

        String content = stringValue.replace("\\n", "\\0A");

        return irName + " = constant " + arrayType + " c\"" + content + "\\00\"";
    }

    @Override
    public void mipsDeclare(String label) {
        new MipsAsciiz(label, stringValue);
    }

    @Override
    public void toMips() {
        mipsDeclare(getMipsLabel());
    }
}