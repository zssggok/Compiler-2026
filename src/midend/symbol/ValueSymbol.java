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
        return getSymbolType().isConst();
    }

    public boolean isStatic() {
        return getSymbolType().isStatic();
    }

    public boolean isArray() {
        return getSymbolType().isArray();
    }

    public boolean isChar() {
        return getSymbolType().baseType() == DataType.CHAR;
    }

    public boolean isInt() {
        return getSymbolType().baseType() == DataType.INT;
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
