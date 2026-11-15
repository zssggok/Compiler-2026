package frontend.ast.token;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.lexer.Token;

public class FuncType extends Node {
    private Token token;

    public FuncType() {
        super(SyntaxType.FUNC_TYPE);
    }

    public void parse() {
        token = getPresentToken();
        readToken();
    }

    @Override
    public String toString() {
        return token.getType() + " " + token.getOrigin()
                + "\n<" + this.syntaxType + ">";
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
