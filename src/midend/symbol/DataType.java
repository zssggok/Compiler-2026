package midend.symbol;

public enum DataType {
    /*
    Part1:表达式的类型
     */
    INT,
    CHAR,
    INT_ARRAY,
    CHAR_ARRAY,
    VOID,
    ERROR;

    /*
    Part2:转换方法，从标识符类型到表达式类型
     */
    public static DataType fromSymbolType(SymbolType type) {
        if (!type.isArray()) return type.baseType();
        return switch (type.baseType()) {
            case INT -> INT_ARRAY;
            case CHAR -> CHAR_ARRAY;
            default -> ERROR;
        };
    }

    public boolean isArray() {
        return this == INT_ARRAY || this == CHAR_ARRAY;
    }

    public DataType elementType() {
        return switch (this) {
            case INT_ARRAY -> INT;
            case CHAR_ARRAY -> CHAR;
            default -> this;
        };
    }
}
