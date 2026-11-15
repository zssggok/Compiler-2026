package frontend.ast.decl;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.ConstExp;
import frontend.ast.token.Ident;
import frontend.ast.token.TokenNode;
import frontend.ast.value.ConstInitVal;
import frontend.lexer.TokenType;
import midend.symbol.*;

import java.util.ArrayList;

public class ConstDef extends Node {
    private String baseType;
    private ValueSymbol symbol;

    public ConstDef() {
        super(SyntaxType.CONST_DEF);
    }

    public void parse() {
        //Ident
        this.addNode(new Ident());
        if (getPresentTokenType().equals(TokenType.LBRACK)) {
            //[
            this.addNode(new TokenNode());
            //ConstExp
            this.addNode(new ConstExp());
            //]
            if (getPresentTokenType().equals(TokenType.RBRACK)) {
                this.addNode(new TokenNode());
            } else {
                this.addMissRBrackError();
            }
        }

        //=
        this.addNode(new TokenNode());
        //const_initval
        this.addNode(new ConstInitVal());
    }

    public void visit() {
        super.visit();

        //获取标识符
        Ident ident = (Ident) this.components.get(0);

        //判断是不是数组
        boolean isArray = false;
        for (Node child : components) {
            if (child instanceof TokenNode) {
                TokenNode tokenNode = (TokenNode) child;
                if (tokenNode.getToken().getType().equals(TokenType.LBRACK)) {
                    isArray = true;
                    break;
                }
            }
        }

        for (Node child : components) {
            //检查数组长度是否为int
            if (child instanceof ConstExp) {
                ConstExp length = (ConstExp) child;
                DataType lengthType = length.getDataType();

                if (lengthType != DataType.ERROR && lengthType != DataType.INT) {
                    //e类错误：数组声明中长度的类型不是int
                    addSemanticError(length.getLine(), 'e');
                }

                break;
            }
        }

        //检查initializer和申明的类型是否一致
        DataType expectedType = "int".equals(baseType) ? DataType.INT : DataType.CHAR;
        for (Node child : components) {
            if (child instanceof ConstInitVal) {
                ConstInitVal initVal = (ConstInitVal) child;
                initVal.checkType(expectedType);
            }
        }

        //将新的符号存放在符号表里面
        String symbolName = ident.getTokenString();
        int line = ident.getLine();
        SymbolType symbolType = SymbolType.getValueType(this.baseType, true, false, isArray);
        this.symbol = new ValueSymbol(symbolName, symbolType, line);
        this.symbol.setGlobal(SymbolManager.getCurrentTable() == SymbolManager.getRootTable());
        SymbolManager.addSymbol(this.symbol);

        if (!hasErrors()) {
            if (isArray) {
                //数组,先保存长度
                for (Node child : components) {
                    if (child instanceof ConstExp) {
                        ConstExp length = (ConstExp) child;
                        symbol.setArrayLength(length.calculateConstValue());
                        break;
                    }
                }
            }
            for (Node child : components) {
                //计算并保存常量初值
                if (child instanceof ConstInitVal) {
                    ConstInitVal initVal = (ConstInitVal) child;
                    ArrayList<Integer> values = initVal.calculateConstValues();
                    symbol.setInitialValues(completeInitialValues(values));
                    break;
                }
            }
        }
    }

    public void setBaseType(String baseType) {
        this.baseType = baseType;
    }

    public ValueSymbol getSymbol() {
        return symbol;
    }

    private ArrayList<Integer> completeInitialValues(ArrayList<Integer> values) {
        //填充默认的0
        int size = symbol.isArray() ? symbol.getArrayLength() : 1;

        ArrayList<Integer> completed = new ArrayList<>();

        for (int i = 0; i < size; i++) {
            completed.add(i < values.size() ? values.get(i) : 0);
        }
        return completed;
    }
}
