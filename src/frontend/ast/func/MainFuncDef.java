package frontend.ast.func;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.block.Block;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;
import midend.symbol.SymbolManager;

public class MainFuncDef extends Node {
    public MainFuncDef() {
        super(SyntaxType.MAIN_FUNC_DEF);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        //int
        this.addNode(new TokenNode());
        //main
        this.addNode(new TokenNode());
        //(
        this.addNode(new TokenNode());
        //)
        if (getPresentTokenType().equals(TokenType.RPARENT)) {
            this.addNode(new TokenNode());
        } else {
            addMissRParentError();
        }
        //block
        this.addNode(new Block());
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        DataType previousReturnType = SymbolManager.getCurrentReturnType();

        //因为是main函数，所以必须是int
        SymbolManager.setCurrentReturnType(DataType.INT);

        //进入新的作用域
        SymbolManager.enterScope();
        super.visit();

        //检查是否有返回值
        Block block = (Block) components.get(components.size() - 1);
        block.checkMissingReturn();

        SymbolManager.leaveScope();
        SymbolManager.setCurrentReturnType(previousReturnType);
    }

    //给Visitor提供的读取接口
    public Block getBlock() {
        return (Block) components.get(components.size() - 1);
    }
}
