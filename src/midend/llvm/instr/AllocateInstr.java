package midend.llvm.instr;

import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;

public class AllocateInstr extends Instr {
    private final IrType targetType;

    public AllocateInstr(String irName, IrType targetType) {
        super(new IrPointerType(targetType), irName);
        this.targetType = targetType;
    }

    public IrType getTargetType() {
        return targetType;
    }

    @Override
    public String toString() {
        //eg: %v1 = alloca [5 x i32]
        return irName + " = alloca " + targetType;
    }
}