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

    public boolean isReturnStmt() {
        Node child = components.get(0);

        return child instanceof Stmt && ((Stmt) child).isReturnStmt();
    }

}
