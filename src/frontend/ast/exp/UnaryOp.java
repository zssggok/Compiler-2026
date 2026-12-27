package frontend.ast.exp;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.Token;

public class UnaryOp extends Node {
    public UnaryOp() {
        super(SyntaxType.UNARY_OP);
    }

    /*
    Part1:语法分析部分
     */
    public void parse() {
        //'+' | '−' | '!'
        this.addNode(new TokenNode());
    }

    public Token getToken() {
        TokenNode tokenNode = (TokenNode) components.get(0);
        return tokenNode.getToken();
    }
}
