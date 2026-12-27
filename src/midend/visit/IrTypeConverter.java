package midend.visit;

import midend.llvm.IrBuilder;
import midend.llvm.instr.ExtendInstr;
import midend.llvm.instr.TruncInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;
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

    public static IrValue convert(IrValue value, IrType targetType) {
        IrType sourceType = value.getIrType();

        // 类型相同，无需生成指令
        if (sourceType == targetType) {
            return value;
        }

        //char → int：零扩展
        if ((sourceType == IrBaseType.INT8 || sourceType == IrBaseType.INT1) && targetType == IrBaseType.INT32) {
            ExtendInstr instr = new ExtendInstr(IrBuilder.getLocalVarName(), value, targetType);
            IrBuilder.addInstr(instr);
            return instr;
        }

        //int → char：截断为低 8 位
        if (sourceType == IrBaseType.INT32 && targetType == IrBaseType.INT8) {
            TruncInstr instr = new TruncInstr(IrBuilder.getLocalVarName(), value, targetType);
            IrBuilder.addInstr(instr);
            return instr;
        }

        throw new IllegalStateException("不支持的类型转换：" + sourceType + " → " + targetType);
    }
}
