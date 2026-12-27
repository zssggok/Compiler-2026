package frontend.ast.decl;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.BType;
import midend.symbol.DataType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;

public class ConstDecl extends Node {
    public ConstDecl() {
        super(SyntaxType.CONST_DECL);
    }

    /*
    Part1:语法分析部分
     */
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

    /*
    Part2:语义分析部分
     */
    public void visit() {
        BType btype = (BType) this.components.get(1);
        //综合属性-类型
        DataType baseType = btype.getDataType();

        for (Node node : this.components) {
            if (node instanceof ConstDef) {
                //将属性“继承”下去
                ConstDef constDef = (ConstDef) node;
                constDef.setBaseType(baseType);
            }
            node.visit();
        }
    }
}
