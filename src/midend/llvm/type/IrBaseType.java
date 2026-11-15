package midend.llvm.type;

public class IrBaseType extends IrType {
    public static final IrBaseType VOID = new IrBaseType(0);
    public static final IrBaseType INT1 = new IrBaseType(1);
    public static final IrBaseType INT8 = new IrBaseType(8);
    public static final IrBaseType INT32 = new IrBaseType(32);

    private final int bitWidth;

    private IrBaseType(int bitWidth) {
        this.bitWidth = bitWidth;
    }

    public static IrBaseType GetIrBaseType(int bitWidth) {
        if (bitWidth == 0) {
            return IrBaseType.VOID;
        } else if (bitWidth == 1) {
            return IrBaseType.INT1;
        } else if (bitWidth == 8) {
            return IrBaseType.INT8;
        } else if (bitWidth == 32) {
            return IrBaseType.INT32;
        } else {
            throw new RuntimeException("错误的 Ir类型");
        }
    }

    public int getBitWidth() {
        return bitWidth;
    }

    @Override
    public String toString() {
        if (bitWidth == 0) {
            return "void";
        } else if (bitWidth == 1) {
            return "i1";
        } else if (bitWidth == 8) {
            return "i8";
        } else if (bitWidth == 32) {
            return "i32";
        } else {
            throw new IllegalStateException("错误的位宽: " + bitWidth);
        }
    }
}