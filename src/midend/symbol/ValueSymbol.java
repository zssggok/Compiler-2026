package midend.symbol;

import java.util.ArrayList;

public class ValueSymbol extends Symbol {
    private Integer arrayLength;
    private ArrayList<Integer> initialValues;
    private boolean global;

    public ValueSymbol(String symbolName, SymbolType symbolType, int line) {
        super(symbolName, symbolType, line);
        this.arrayLength = null;
        this.initialValues = null;
        this.global = false;
    }

    /*
    Part1:设置符号相关信息
    */
    public void setArrayLength(int arrayLength) {
        this.arrayLength = arrayLength;
    }

    public void setInitialValues(ArrayList<Integer> values) {
        this.initialValues = new ArrayList<>(values);
    }

    public void setGlobal(boolean global) {
        this.global = global;
    }

    /*
    Part2:获取符号的性质
     */
    public boolean isConst() {
        return switch (getSymbolType()) {
            case CONST_INT, CONST_CHAR,
                 CONST_INT_ARRAY, CONST_CHAR_ARRAY -> true;
            default -> false;
        };
    }

    public boolean isStatic() {
        return switch (getSymbolType()) {
            case STATIC_INT, STATIC_CHAR,
                 STATIC_INT_ARRAY, STATIC_CHAR_ARRAY -> true;
            default -> false;
        };
    }

    public boolean isArray() {
        return switch (getSymbolType()) {
            case INT_ARRAY, CONST_INT_ARRAY, STATIC_INT_ARRAY,
                 CHAR_ARRAY, CONST_CHAR_ARRAY, STATIC_CHAR_ARRAY -> true;
            default -> false;
        };
    }

    public boolean isChar() {
        return switch (getSymbolType()) {
            case CHAR, CONST_CHAR, STATIC_CHAR,
                 CHAR_ARRAY, CONST_CHAR_ARRAY, STATIC_CHAR_ARRAY -> true;
            default -> false;
        };
    }

    public boolean isInt() {
        return switch (getSymbolType()) {
            case INT,  CONST_INT, STATIC_INT,
                 INT_ARRAY, CONST_INT_ARRAY, STATIC_INT_ARRAY -> true;
            default -> false;
        };
    }

    /*
    Part3:获取符号的相关信息
     */
    public Integer getArrayLength() {
        return arrayLength;
    }

    public boolean hasInitialValues() {
        return initialValues != null;
    }

    public ArrayList<Integer> getInitialValues() {
        return new ArrayList<>(initialValues);
    }

    public int getConstValue() {
        return initialValues.get(0);
    }

    public int getConstElement(int index) {
        return initialValues.get(index);
    }

    public boolean isGlobal() {
        return global;
    }

}
