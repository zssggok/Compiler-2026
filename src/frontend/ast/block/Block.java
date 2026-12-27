package frontend.ast.block;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;

import java.util.ArrayList;

public class Block extends Node {
    public Block() {
        super(SyntaxType.BLOCK);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        //{
        this.addNode(new TokenNode());
        //block_item
        while (!getPresentTokenType().equals(TokenType.RBRACE)) {
            this.addNode(new BlockItem());
        }
        //}
        this.addNode(new TokenNode());
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();
    }

    public void checkMissingReturn() {
        //函数会调用此方法，检查是否以return语句结尾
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

    //给Visitot提供的读取接口
    public ArrayList<BlockItem> getBlockItems() {
        ArrayList<BlockItem> blockItems = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof BlockItem) {
                blockItems.add((BlockItem) child);
            }
        }

        return blockItems;
    }
}
