package frontend.ast.func;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.BType;
import frontend.ast.token.Ident;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.SymbolManager;
import midend.symbol.SymbolType;
import midend.symbol.ValueSymbol;

public class FuncFormalParam extends Node {
    private ValueSymbol symbol;

    public FuncFormalParam() {
        super(SyntaxType.FUNC_FORMAL_PARAM);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        //Btype
        this.addNode(new BType());
        //Ident
        this.addNode(new Ident());

        if (getPresentTokenType().equals(TokenType.LBRACK)) {
            //[
            this.addNode(new TokenNode());
            //]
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
        BType btype = (BType) components.get(0);
        Ident ident = (Ident) components.get(1);

        //检查是否为数组形参
        boolean isArray = false;
        for (Node child : components) {
            if (child instanceof TokenNode) {
                TokenNode tokenNode = (TokenNode) child;
                if (tokenNode.getToken().getType() == TokenType.LBRACK) {
                    //有[就可以认为是数组形参
                    isArray = true;
                    break;
                }
            }
        }

        for (Node component : components) {
            component.visit();
        }

        //将形参存入符号表
        SymbolType symbolType = SymbolType.getValueType(btype.getDataType(), false, false, isArray);
        String symbolName = ident.getTokenString();
        int line = ident.getLine();
        symbol = new ValueSymbol(symbolName, symbolType, line);
        SymbolManager.addSymbol(symbol);
    }

    public ValueSymbol getSymbol() {
        return symbol;
    }
}
