package frontend.ast.decl;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.BType;
import midend.symbol.DataType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;

public class VarDecl extends Node {
    private boolean isStatic =  false;

    public VarDecl() {
        super(SyntaxType.VAR_DECL);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        if (getPresentTokenType().equals(TokenType.STATICTK)) {
            //static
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

        //;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        BType btype = null;
        if (isStatic) {
            btype = (BType)this.components.get(1);
        } else {
            btype = (BType)this.components.get(0);
        }
        DataType baseType = btype.getDataType();

        for (Node node : this.components) {
            if (node instanceof VarDef) {
                //把属性继承下去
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
