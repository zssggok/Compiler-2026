package frontend.ast.block;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.decl.Decl;
import frontend.ast.stmt.Stmt;
import frontend.lexer.TokenType;
import frontend.parser.SyntaxCheck;

public class BlockItem extends Node {
    public BlockItem() {
        super(SyntaxType.BLOCK_ITEM);
        this.isPrint = false;
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        TokenType type = getPresentTokenType();
        //Decl或者Stmt
        if (SyntaxCheck.isBlockDeclStart(type)) {
            this.addNode(new Decl());
        } else {
            this.addNode(new Stmt());
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();
    }

    public boolean isReturnStmt() {
        //Block会调用此方法，判断某个语句是不是return语句
        Node child = components.get(0);

        return child instanceof Stmt && ((Stmt) child).isReturnStmt();
    }

    //给Visitor提供的读取接口
    public boolean isDecl() {
        return components.get(0) instanceof Decl;
    }

    public Decl getDecl() {
        return (Decl) components.get(0);
    }

    public Stmt getStmt() {
        return (Stmt) components.get(0);
    }
}
