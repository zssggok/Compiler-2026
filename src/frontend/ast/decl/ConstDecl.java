package frontend.ast.decl;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.BType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;

public class ConstDecl extends Node {
    public ConstDecl() {
        super(SyntaxType.CONST_DECL);
    }

    public void parse() {
        //const
        this.addNode(new TokenNode());
        //Btype
        this.addNode(new BType());
        //const_def
        this.addNode(new ConstDef());

        while (getPresentTokenType().equals(TokenType.COMMA)) {
            //,
            this.addNode(new TokenNode());
            //const_def
            this.addNode(new ConstDef());
        }

        //;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    public void visit() {
        BType btype = (BType) this.components.get(1);
        String baseType = btype.getTokenString();

        for (Node node : this.components) {
            if (node instanceof ConstDef) {
                ConstDef constDef = (ConstDef) node;
                constDef.setBaseType(baseType);
            }
            node.visit();
        }
    }
}
