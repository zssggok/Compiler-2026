package midend.symbol;

public enum SymbolType {
    /*
    Part1:符号的类型
    基本类型 + 是否为常量 + 是否static
     */
    INT("Int"),
    CONST_INT("ConstInt"),
    STATIC_INT("StaticInt"),

    INT_ARRAY("IntArray"),
    CONST_INT_ARRAY("ConstIntArray"),
    STATIC_INT_ARRAY("StaticIntArray"),

    CHAR("Char"),
    CONST_CHAR("ConstChar"),
    STATIC_CHAR("StaticChar"),

    CHAR_ARRAY("CharArray"),
    CONST_CHAR_ARRAY("ConstCharArray"),
    STATIC_CHAR_ARRAY("StaticCharArray"),

    VOID_FUNC("VoidFunc"),
    INT_FUNC("IntFunc"),
    CHAR_FUNC("CharFunc"),

    ERROR("Error");

    //以下内容仅仅是便于输出
    private final String typeName;

    SymbolType(String typeName) {
        this.typeName = typeName;
    }

    /*
    Part2:辅助方法，用于根据识别到的信息合成符号类型
     */
    public static SymbolType getValueType(String baseType, boolean isConst, boolean isStatic, boolean isArray) {
        //合成变量，常量和数组
        SymbolType result;
        if (baseType.equals("int")) {
            if (isConst) {
                if (isArray) {
                    result = CONST_INT_ARRAY;
                } else {
                    result = CONST_INT;
                }
            } else if (isStatic) {
                if (isArray) {
                    result = STATIC_INT_ARRAY;
                } else {
                    result = STATIC_INT;
                }
            } else {
                if (isArray) {
                    result = INT_ARRAY;
                } else {
                    result = INT;
                }
            }

        } else if (baseType.equals("char")) {
            if (isConst) {
                if (isArray) {
                    result = CONST_CHAR_ARRAY;
                } else  {
                    result = CONST_CHAR;
                }
            } else if (isStatic) {
                if (isArray) {
                    result = STATIC_CHAR_ARRAY;
                } else {
                    result = STATIC_CHAR;
                }
            } else {
                if (isArray) {
                    result = CHAR_ARRAY;
                } else {
                    result = CHAR;
                }
            }
        } else {
            result = ERROR;
        }
        return result;
    }

    public static SymbolType getFuncType(String returnType) {
        //合成函数类型
        if (returnType.equals("void")) {
            return VOID_FUNC;
        } else if (returnType.equals("int")) {
            return INT_FUNC;
        } else if (returnType.equals("char")) {
            return CHAR_FUNC;
        } else {
            return ERROR;
        }
    }

    /*
    Part3:用于打印符号信息
     */
    @Override
    public String toString() {
        return typeName;
    }
}