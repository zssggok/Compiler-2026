package frontend.ast.decl;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.ConstExp;
import frontend.ast.token.Ident;
import frontend.ast.token.TokenNode;
import frontend.ast.value.InitVal;
import frontend.lexer.TokenType;
import midend.symbol.*;

import java.util.ArrayList;

public class VarDef extends Node {
    private boolean isStatic = false;
    private String baseType;
    private ValueSymbol symbol;

    public VarDef() {
        super(SyntaxType.VAR_DEF);
    }

    @Override
    public void parse() {
        //Ident
        this.addNode(new Ident());
        if (getPresentTokenType().equals(TokenType.LBRACK)) {
            // [
            this.addNode(new TokenNode());
            // ConstExp
            this.addNode(new ConstExp());
            // ]
            if (getPresentTokenType().equals(TokenType.RBRACK)) {
                this.addNode(new TokenNode());
            } else {
                this.addMissRBrackError();
            }
        }
        if (getPresentTokenType().equals(TokenType.ASSIGN)) {
            //=
            this.addNode(new TokenNode());
            //Initval
            this.addNode(new InitVal());
        }
    }

    @Override
    public void visit() {
        super.visit();

        //提取标识符
        Ident ident = (Ident) this.components.get(0);

        //判断是否为数组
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
            //判断数组长度是否为int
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
            if (child instanceof InitVal) {
                InitVal initVal = (InitVal) child;
                initVal.checkType(expectedType);
            }
        }

        //将新的符号存放在符号表里面
        String symbolName = ident.getTokenString();
        int line = ident.getLine();
        SymbolType symbolType = SymbolType.getValueType(this.baseType, false, isStatic, isArray);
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

            if (symbol.isGlobal() || symbol.isStatic()) {
                //必须先申明，因为varDef可能不带initVal
                ArrayList<Integer> values = new ArrayList<>();
                //寻找initVal
                for (Node child : components) {
                    if (child instanceof InitVal) {
                        InitVal initVal = (InitVal) child;
                        values = initVal.calculateConstValues();
                        break;
                    }
                }
                symbol.setInitialValues(completeInitialValues(values));
            }
        }

    }

    public void setStaticTrue() {
        isStatic = true;
    }

    public void setBaseType(String baseType) {
        this.baseType = baseType;
    }

    public ValueSymbol getSymbol() {
        return symbol;
    }

    private ArrayList<Integer> completeInitialValues(ArrayList<Integer> values) {
        int size = symbol.isArray() ? symbol.getArrayLength() : 1;

        ArrayList<Integer> completed = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            completed.add(i < values.size() ? values.get(i) : 0);
        }

        return completed;
    }
}
