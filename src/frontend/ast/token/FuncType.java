package frontend.ast.token;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.lexer.Token;
import midend.symbol.DataType;

public class FuncType extends Node {
    private Token token;

    public FuncType() {
        super(SyntaxType.FUNC_TYPE);
    }

    /*
    Part1:语法分析
     */
    @Override
    public void parse() {
        token = peek(0);
        readToken();
    }

    public Token getToken() {
        return token;
    }

    public DataType getDataType() {
        return TypeKeyword.toDataType(token.getType());
    }

    public int getLine() {
        return token.getLine();
    }

    @Override
    public String toString() {
        return token.getType() + " " + token.getOrigin()
                + "\n<" + this.syntaxType + ">";
    }
}
