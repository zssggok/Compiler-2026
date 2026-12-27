package midend.visit;

import midend.llvm.type.IrBaseType;
import midend.symbol.DataType;

public class IrTypeConverter {
    public static IrBaseType toIrScalar(DataType type) {
        return switch (type) {
            case INT -> IrBaseType.INT32;
            case CHAR -> IrBaseType.INT8;
            case VOID -> IrBaseType.VOID;
            default -> throw new IllegalArgumentException("Expected a scalar type: " + type);
        };
    }
}
