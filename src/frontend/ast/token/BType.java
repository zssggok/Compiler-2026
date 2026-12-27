package frontend.ast.token;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.lexer.Token;
import midend.symbol.DataType;

public class BType extends Node {
    private Token token;

    public BType() {
        super(SyntaxType.BTYPE);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        this.token = peek(0);
        readToken();
    }

    public Token getToken() {
        return token;
    }

    public int getLine() {
        return token.getLine();
    }

    public DataType getDataType() {
        return TypeKeyword.toDataType(token.getType());
    }

    @Override
    public String toString() {
        return token.getType() + " " + token.getOrigin();
    }
}
