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
        return switch (type) {
            case INT, CONST_INT, STATIC_INT, INT_FUNC -> INT;

            case CHAR, CONST_CHAR, STATIC_CHAR, CHAR_FUNC -> CHAR;

            case INT_ARRAY, CONST_INT_ARRAY, STATIC_INT_ARRAY -> INT_ARRAY;

            case CHAR_ARRAY, CONST_CHAR_ARRAY, STATIC_CHAR_ARRAY -> CHAR_ARRAY;

            case VOID_FUNC -> VOID;

            case ERROR -> ERROR;
        };
    }
}