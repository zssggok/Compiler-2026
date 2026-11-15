package frontend.ast.decl;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.lexer.TokenType;

public class Decl extends Node {
    public Decl() {
        super(SyntaxType.DECL);
        this.isPrint = false;
    }

    public void parse() {
        //const_decl
        if (getPresentTokenType().equals(TokenType.CONSTTK)) {
            this.addNode(new ConstDecl());
        } else {
            this.addNode(new VarDecl());
        }
    }
}
