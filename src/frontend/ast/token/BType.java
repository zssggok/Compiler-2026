package frontend.ast.token;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.lexer.Token;

public class BType extends Node {
    private Token token;

    public BType() {
        super(SyntaxType.BTYPE);
    }

    @Override
    public void parse() {
        this.token = getPresentToken();
        readToken();
    }

    @Override
    public String toString() {
        return token.getType() + " " + token.getOrigin();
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
}
