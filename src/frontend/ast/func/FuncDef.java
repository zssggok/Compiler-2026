package frontend.ast.func;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.block.Block;
import frontend.ast.token.FuncType;
import frontend.ast.token.Ident;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import frontend.parser.SyntaxCheck;
import midend.symbol.*;

public class FuncDef extends Node {
    public FuncDef() {
        super(SyntaxType.FUNC_DEF);
    }
    private FuncSymbol symbol;

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        //func_type
        this.addNode(new FuncType());
        //Ident
        this.addNode(new Ident());
        //(
        this.addNode(new TokenNode());
        //func_f_params
        if (SyntaxCheck.isBTypeStart(getPresentTokenType())) {
            this.addNode(new FuncFormalParamS());
        }
        //)
        if (getPresentTokenType().equals(TokenType.RPARENT)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissRParentError();
        }
        //block
        this.addNode(new Block());
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        //函数返回值类型
        FuncType funcType = (FuncType) components.get(0);
        //函数标识符
        Ident ident = (Ident) components.get(1);
        //转化为真正的函数类型
        SymbolType symbolType = SymbolType.getFuncType(funcType.getDataType());
        //存入符号表
        this.symbol = new FuncSymbol(ident.getTokenString(), symbolType, ident.getLine());
        SymbolManager.addSymbol(this.symbol);

        //保存之前的状态，设置当前函数的返回类型
        DataType previousReturnType = SymbolManager.getCurrentReturnType();
        SymbolManager.setCurrentReturnType(DataType.fromSymbolType(symbolType));

        //进入新的作用域
        SymbolManager.enterScope();

        //遍历子节点
        for (Node child : components) {
            child.visit();
            if (child instanceof FuncFormalParamS) {
                FuncFormalParamS params = (FuncFormalParamS) child;
                //将函数的形参加入符号记录中
                for (ValueSymbol param : params.getFormalParams()) {
                    this.symbol.addFormalParam(param);
                }
            }
        }

        if (symbolType.baseType() != DataType.VOID) {
            //如果函数类型不是void，检查有没有return语句
            Block block = (Block) components.get(components.size() - 1);
            block.checkMissingReturn();
        }

        //退出作用域
        SymbolManager.leaveScope();

        //当前函数分析结束，恢复状态
        SymbolManager.setCurrentReturnType(previousReturnType);
    }

    //给Visitor提供的接口
    public FuncSymbol getSymbol() {
        return symbol;
    }

    public Block getBlock() {
        return (Block) components.get(components.size() - 1);
    }
}
