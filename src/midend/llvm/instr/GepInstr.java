package midend.llvm.instr;

import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

public class GepInstr extends Instr {

    public GepInstr(String irName, IrValue pointer, IrValue offset) {
        super(new IrPointerType(getElementType(pointer)), irName);

        this.addUseValue(pointer);
        this.addUseValue(offset);
    }

    private static IrType getElementType(IrValue pointer) {
        IrType targetType = ((IrPointerType) pointer.getIrType()).getTargetType();

        if (targetType instanceof IrArrayType arrayType) {
            return arrayType.getElementType();
        }

        return targetType;
    }

    public IrValue getPointer() {
        return useValueList.get(0);
    }

    public IrValue getOffset() {
        return useValueList.get(1);
    }

    @Override
    public String toString() {
        IrValue pointer = getPointer();
        IrValue offset = getOffset();
        IrType targetType = ((IrPointerType) pointer.getIrType()).getTargetType();

        //%element = getelementptr inbounds [5 x i32], [5 x i32]* %array, i32 0, i32 2
        StringBuilder builder = new StringBuilder();

        builder.append(irName)
                .append(" = getelementptr inbounds ")
                .append(targetType)
                .append(", ")
                .append(pointer.getIrType())
                .append(" ")
                .append(pointer.getIrName());

        if (targetType instanceof IrArrayType) {
            builder.append(", i32 0");
        }

        builder.append(", ")
                .append(offset.getIrType())
                .append(" ")
                .append(offset.getIrName());

        return builder.toString();
    }
}