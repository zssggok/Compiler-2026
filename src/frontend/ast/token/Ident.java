package frontend.ast.token;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.lexer.Token;

public class Ident extends Node {
    private Token token;

    public Ident() {
        super(SyntaxType.IDENT);
    }

    /*
    Part1:语法部分
     */
    @Override
    public void parse() {
        token = peek(0);
        readToken();
    }

    public Token getToken() {
        return token;
    }

    public String getTokenString() {
        return token.getOrigin();
    }

    public int getLine() {
        return token.getLine();
    }

    @Override
    public String toString() {
        return token.getType() + " " + token.getOrigin();
    }

}
