package midend.symbol;

public abstract class Symbol {
    //符号的名字
    private final String symbolName;
    //符号的类型
    private final SymbolType symbolType;
    //符号定义处标识符所在的行号
    private final int line;

    protected Symbol(String symbolName, SymbolType symbolType, int line) {
        this.symbolName = symbolName;
        this.symbolType = symbolType;
        this.line = line;
    }

    public String getSymbolName() {
        return symbolName;
    }

    public SymbolType getSymbolType() {
        return symbolType;
    }

    public int getLine() {
        return line;
    }

    @Override
    public String toString() {
        return symbolName + " " + symbolType;
    }
}