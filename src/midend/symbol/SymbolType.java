package midend.symbol;

public record SymbolType(DataType baseType, boolean isArray, boolean isConst, boolean isStatic,
                         boolean isFunction) {
    public static SymbolType getValueType(DataType baseType, boolean isConst, boolean isStatic, boolean isArray) {
        return new SymbolType(baseType, isArray, isConst, isStatic, false);
    }

    public static SymbolType getFuncType(DataType returnType) {
        return new SymbolType(returnType, false, false, false, true);
    }

    @Override
    public String toString() {
        String name = switch (baseType) {
            case INT -> "Int";
            case CHAR -> "Char";
            case VOID -> "Void";
            default -> "Error";
        };
        String prefix = isConst ? "Const" : isStatic ? "Static" : "";
        String suffix = isFunction ? "Func" : isArray ? "Array" : "";
        return prefix + name + suffix;
    }
}
