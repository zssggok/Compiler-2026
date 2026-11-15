package frontend.ast.block;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;

public class Block extends Node {
    public Block() {
        super(SyntaxType.BLOCK);
    }

    public void parse() {
        //{
        this.addNode(new TokenNode());
        //block_item
        while (!getPresentTokenType().equals(TokenType.RBRACE)) {
            this.addNode(new BlockItem());
        }
        this.addNode(new TokenNode());
    }

    public void checkMissingReturn() {
        boolean endsWithReturn = false;

        if (components.size() > 2) {
            //空块只有 { 和 }，不能取倒数第二个作为 BlockItem
            BlockItem lastItem = (BlockItem) components.get(components.size() - 2);
            endsWithReturn = lastItem.isReturnStmt();
        }

        if (!endsWithReturn) {
            TokenNode rightBrace = (TokenNode) components.get(components.size() - 1);
            //g类错误：函数最后不是由return结尾
            addSemanticError(rightBrace.getLine(), 'g');
        }
    }
}
