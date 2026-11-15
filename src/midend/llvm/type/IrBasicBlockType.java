package midend.llvm.type;

public class IrBasicBlockType extends IrType {
    public static final IrBasicBlockType LABEL = new IrBasicBlockType();

    private IrBasicBlockType() {}

    @Override
    public String toString() {
        return "label";
    }
}