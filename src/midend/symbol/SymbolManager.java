package midend.symbol;

import error.ErrorHandler;

import java.util.HashMap;

public class SymbolManager {
    //全局符号表
    private static SymbolTable rootTable;
    //当前符号表
    private static SymbolTable currentTable;
    //下一张符号表的编号
    private static int nextScopeId;
    //当前函数的返回类型
    private static DataType currentReturnType = DataType.ERROR;
    //库函数符号信息
    private static HashMap<String, FuncSymbol> libraryFunctions;
    //记录当前嵌套了几层循环
    private static int loopDepth = 0;
    //记录当前嵌套了基层switch
    private static int switchDepth = 0;
    //错误处理器
    private static ErrorHandler errorHandler;

    /*
    Part1:符号管理器的初始化
     */
    public static void init(ErrorHandler handler) {
        errorHandler = handler;
        //初始化全局符号表
        rootTable = new SymbolTable(1, null);
        currentTable = rootTable;
        nextScopeId = 2;
        //库函数初始化
        libraryFunctions = new HashMap<>();
        initLibraryFunctions();
    }

    private static void initLibraryFunctions() {
        //初始化库函数
        addLibraryFunction("get_int", DataType.INT);
        addLibraryFunction("get_char", DataType.CHAR);
        addLibraryFunction("get_string", DataType.VOID, DataType.CHAR_ARRAY, DataType.INT);
        addLibraryFunction("put_int", DataType.VOID, DataType.INT);
        addLibraryFunction("put_char", DataType.VOID, DataType.CHAR);
        addLibraryFunction("put_string", DataType.VOID, DataType.CHAR_ARRAY);
    }

    private static void addLibraryFunction(String name, DataType returnType, DataType... paramTypes) {
        //将库函数添加到符号表里面
        FuncSymbol function = new FuncSymbol(name, SymbolType.getFuncType(returnType), 0);
        for (int i = 0; i < paramTypes.length; i++) {
            DataType type = paramTypes[i];
            SymbolType symbolType = SymbolType.getValueType(type.elementType(), false, false, type.isArray());
            ValueSymbol param = new ValueSymbol("param" + i, symbolType, 0);
            function.addFormalParam(param);
        }
        libraryFunctions.put(name, function);
    }

    /*
    Part2:子表管理
     */
    public static void enterScope() {
        //开辟子表，进入新的作用域
        SymbolTable child = new SymbolTable(nextScopeId++, currentTable);
        currentTable.addChild(child);
        currentTable = child;
    }

    public static void leaveScope() {
        //离开子表，返回旧的作用域
        if (currentTable.getParent() != null) {
            currentTable = currentTable.getParent();
        }
    }

    /*
    Part3:符号管理
     */
    public static void addSymbol(Symbol symbol) {
        //添加新的符号
        boolean added = currentTable.addSymbol(symbol);

        if (!added) {
            //错误类型b:符号重复定理
            errorHandler.addError(symbol.getLine(), 'b');
        }
    }

    public static Symbol findSymbol(String name) {
        //寻找特定符号
        SymbolTable table = currentTable;

        while (table != null) {
            Symbol symbol = table.findLocal(name);
            if (symbol != null) {
                return symbol;
            }
            //向上寻找符号
            table = table.getParent();
        }

        return libraryFunctions.get(name);
    }

    public static boolean isLibraryFunction(FuncSymbol symbol) {
        return libraryFunctions.get(symbol.getSymbolName()) == symbol;
    }

    /*
    Part4:while与switch语句管理
     */
    public static void enterLoop() {
        //进入循环
        loopDepth++;
    }

    public static void leaveLoop() {
        //离开循环
        loopDepth--;
    }

    public static void enterSwitch() {
        //进入switch
        switchDepth++;
    }

    public static void leaveSwitch() {
        //离开switch
        switchDepth--;
    }

    public static boolean canBreak() {
        //判断是否可以break（在循环或者switch中）
        return loopDepth > 0 || switchDepth > 0;
    }

    public static boolean canContinue() {
        //判断是否可以continue（在循环中）
        return loopDepth > 0;
    }

    /*
    Part5:作用域信息管理
     */
    public static SymbolTable getRootTable() {
        //获取全局符号表
        return rootTable;
    }

    public static SymbolTable getCurrentTable() {
        //获取当前符号表
        return currentTable;
    }

    public static DataType getCurrentReturnType() {
        //获取当前函数的返回类型
        return currentReturnType;
    }

    public static void setCurrentReturnType(DataType returnType) {
        //更新当前函数返回类型
        currentReturnType = returnType;
    }
}
