package frontend.ast;

import frontend.ast.decl.Decl;
import frontend.ast.func.FuncDef;
import frontend.ast.func.MainFuncDef;
import frontend.parser.SyntaxCheck;

public class CompUnit extends Node {
    public CompUnit() {
        super(SyntaxType.COMP_UNIT);
    }

    @Override
    public void parse() {
        //Decl
        while (SyntaxCheck.isGlobalDeclStart(getPresentTokenType(), peek(1).getType(), peek(2).getType())) {
            this.addNode(new Decl());
        }

        //Func
        while (SyntaxCheck.isFuncDefStart(getPresentTokenType(), peek(1).getType())) {
            this.addNode(new FuncDef());
        }

        //MainFunc
        this.addNode(new MainFuncDef());
    }
}
