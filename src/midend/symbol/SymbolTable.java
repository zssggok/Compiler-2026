package midend.symbol;

import java.util.ArrayList;
import java.util.LinkedHashMap;

public class SymbolTable {
    //本层表的编号
    private int scopeId;
    //直接外层符号表
    private SymbolTable parent;
    //表内包含的符号
    private LinkedHashMap<String, Symbol> symbols;
    private ArrayList<SymbolTable> children;

    public SymbolTable(int scopeId, SymbolTable parent) {
        this.scopeId = scopeId;
        this.parent = parent;
        this.symbols = new LinkedHashMap<>();
        this.children = new ArrayList<>();
    }

    /*
    Part1:管理本层表的符号
     */
    public boolean addSymbol(Symbol symbol) {
        //添加新的符号
        String name = symbol.getSymbolName();

        if (symbols.containsKey(name)) {
            //如果符号已经被定义，则返回false
            return false;
        }

        symbols.put(name, symbol);
        return true;
    }

    public Symbol findLocal(String name) {
        //在本层表中查找某个符号
        return symbols.get(name);
    }

    /*
    Part2:管理子表与上层表
     */
    public void addChild(SymbolTable child) {
        children.add(child);
    }

    public SymbolTable getParent() {
        return parent;
    }

    /*
    Part3:输出管理
     */
    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();

        for (Symbol symbol : symbols.values()) {
            builder.append(scopeId)
                    .append(" ")
                    .append(symbol)
                    .append("\n");
        }

        for (SymbolTable child : children) {
            builder.append(child);
        }

        return builder.toString();
    }
}