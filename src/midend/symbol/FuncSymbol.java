package midend.symbol;

import java.util.ArrayList;

public class FuncSymbol extends Symbol {
    //形参列表
    private final ArrayList<ValueSymbol> formalParams;

    public FuncSymbol(String symbolName, SymbolType symbolType, int line) {
        super(symbolName, symbolType, line);
        this.formalParams = new ArrayList<>();
    }

    /*
    Part1:形参的管理与判断
     */
    public void addFormalParam(ValueSymbol param) {
        formalParams.add(param);
    }

    public int getParamCount() {
        return formalParams.size();
    }

    public ValueSymbol getFormalParam(int index) {
        return formalParams.get(index);
    }
}