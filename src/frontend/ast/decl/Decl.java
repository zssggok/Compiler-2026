package frontend.ast.decl;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.lexer.TokenType;

public class Decl extends Node {
    public Decl() {
        super(SyntaxType.DECL);
        this.isPrint = false;
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        //const_decl
        if (getPresentTokenType().equals(TokenType.CONSTTK)) {
            //const类型的申明
            this.addNode(new ConstDecl());
        } else {
            //var类型的申明
            this.addNode(new VarDecl());
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();
    }
}
