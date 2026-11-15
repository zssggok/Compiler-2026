package frontend.ast.decl;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.BType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;

public class VarDecl extends Node {
    private boolean isStatic =  false;

    public VarDecl() {
        super(SyntaxType.VAR_DECL);
    }

    @Override
    public void parse() {
        //static
        if (getPresentTokenType().equals(TokenType.STATICTK)) {
            this.addNode(new TokenNode());
            this.isStatic = true;
        }
        //Btype
        this.addNode(new BType());
        //var_def
        this.addNode(new VarDef());

        while (getPresentTokenType().equals(TokenType.COMMA)) {
            //,
            this.addNode(new TokenNode());
            //var_def
            this.addNode(new VarDef());
        }

        // ;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    @Override
    public void visit() {
        BType btype = null;
        if (isStatic) {
            btype = (BType)this.components.get(1);
        } else {
            btype = (BType)this.components.get(0);
        }
        String baseType = null;
        baseType = btype.getTokenString();

        for (Node node : this.components) {
            if (node instanceof VarDef) {
                VarDef varDef = (VarDef)node;
                if (isStatic) {
                    varDef.setStaticTrue();
                }
                varDef.setBaseType(baseType);
            }
            node.visit();
        }
    }

}
