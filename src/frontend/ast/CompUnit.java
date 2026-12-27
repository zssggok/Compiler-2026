package frontend.ast;

import frontend.ast.decl.Decl;
import frontend.ast.func.FuncDef;
import frontend.ast.func.MainFuncDef;
import frontend.parser.SyntaxCheck;

import java.util.ArrayList;

public class CompUnit extends Node {
    public CompUnit() {
        super(SyntaxType.COMP_UNIT);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        //Decl
        while (SyntaxCheck.isGlobalDeclStart(peek(0).getType(), peek(1).getType(), peek(2).getType())) {
            this.addNode(new Decl());
        }

        //Func
        while (SyntaxCheck.isFuncDefStart(peek(0).getType(), peek(1).getType())) {
            this.addNode(new FuncDef());
        }

        //MainFunc
        this.addNode(new MainFuncDef());
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();
    }

    //给Visitor提供的读取接口
    public ArrayList<Decl> getDecls() {
        //获取所有的全局声明
        ArrayList<Decl> decls = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof Decl) {
                decls.add((Decl) child);
            }
        }

        return decls;
    }

    public ArrayList<FuncDef> getFuncDefs() {
        //获取函数定义
        ArrayList<FuncDef> funcDefs = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof FuncDef) {
                funcDefs.add((FuncDef) child);
            }
        }

        return funcDefs;
    }

    public MainFuncDef getMainFuncDef() {
        //获取主函数
        return (MainFuncDef) components.get(components.size() - 1);
    }
}
