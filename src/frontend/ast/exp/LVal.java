package frontend.ast.exp;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.Ident;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;
import midend.symbol.Symbol;
import midend.symbol.SymbolManager;
import midend.symbol.ValueSymbol;

public class LVal extends Node {
    //表达式类型
    private DataType dataType = DataType.ERROR;
    //表达式符号
    private ValueSymbol symbol = null;

    public LVal() {
        super(SyntaxType.LVAL_EXP);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        //Ident
        this.addNode(new Ident());
        if (getPresentTokenType().equals(TokenType.LBRACK)) {
            // [
            this.addNode(new TokenNode());
            // Exp
            this.addNode(new Exp());
            // ]
            if (getPresentTokenType().equals(TokenType.RBRACK)) {
                this.addNode(new TokenNode());
            } else {
                this.addMissRBrackError();
            }
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        //先遍历子节点
        super.visit();

        //获取标识符
        Ident ident = (Ident) components.get(0);
        Symbol found = SymbolManager.findSymbol(ident.getTokenString());

        //判断符号是否合法
        int line = ident.getLine();
        if (found == null) {
            //c类错误:没有找到相应符号
            addSemanticError(line, 'c');
            return;
        }
        if (!(found instanceof ValueSymbol)) {
            //e类错误:函数名当作变量使用
            addSemanticError(line, 'e');
            return;
        }

        //符号合法，进行下一步判断
        symbol = (ValueSymbol) found;

        //下标合法性判断
        Exp indexExp = null;
        for (Node child : components) {
            if (child instanceof Exp) {
                indexExp = (Exp) child;
                break;
            }
        }

        if (indexExp == null) {
            //不存在下标
            dataType = DataType.fromSymbolType(symbol.getSymbolType());
        } else {
            if (!symbol.isArray()) {
                //e类错误：对非数组使用下标
                addSemanticError(line, 'e');
                return;
            }
            DataType indexType = indexExp.getDataType();

            if (indexType == DataType.ERROR) {
                //下标已经出错，不追加连锁错误
                return;
            } else if (indexType != DataType.INT) {
                //e类错误：下标不是int
                addSemanticError(line, 'e');
                return;
            }

            //下表合法，获取左值类型
            if (symbol.isChar()) {
                dataType = DataType.CHAR;
            } else {
                dataType = DataType.INT;
            }
        }
    }

    public DataType getDataType() {
        return dataType;
    }

    public ValueSymbol getSymbol() {
        return symbol;
    }

    public int getLine() {
        Ident ident = (Ident) components.get(0);
        return ident.getLine();
    }

    public int calculateConstValue() {
        for (Node child : components) {
            if (child instanceof Exp) {
                Exp indexExp = (Exp) child;
                int index = indexExp.calculateConstValue();
                return symbol.getConstElement(index);
            }
        }

        return symbol.getConstValue();
    }

    //给Visitor提供的接口，获取下标
    public Exp getIndexExp() {
        for (Node child : components) {
            if (child instanceof Exp) {
                return (Exp) child;
            }
        }

        return null;
    }
}
