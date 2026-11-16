package midend.symbol;

import midend.llvm.value.IrValue;

public abstract class Symbol {
    //符号的名字
    private final String symbolName;
    //符号的类型
    private final SymbolType symbolType;
    //符号定义处标识符所在的行号
    private final int line;
    //符号对应的IR对象
    private IrValue irValue;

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

    public void setIrValue(IrValue irValue) {
        this.irValue = irValue;
    }

    public IrValue getIrValue() {
        return irValue;
    }

    @Override
    public String toString() {
        return symbolName + " " + symbolType;
    }
}