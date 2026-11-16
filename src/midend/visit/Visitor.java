package midend.visit;

import frontend.ast.CompUnit;
import frontend.ast.decl.Decl;
import frontend.ast.func.FuncDef;
import frontend.ast.func.MainFuncDef;
import java.util.ArrayList;

public class Visitor {
    private final CompUnit compUnit;
    private final ArrayList<Decl> decls;
    private final ArrayList<FuncDef> funcDefs;
    private final MainFuncDef mainFuncDef;

    public Visitor(CompUnit compUnit) {
        this.compUnit = compUnit;
        this.decls = compUnit.getDecls();
        this.funcDefs = compUnit.getFuncDefs();
        this.mainFuncDef = compUnit.getMainFuncDef();
    }

    public void visit() {
        //全局声明
        for (Decl decl : this.decls) {
            VisitorDecl.visitDecl(decl);
        }

        //普通函数
        for (FuncDef funcDef : this.funcDefs) {
            VisitorFuncDef.visitFuncDef(funcDef);
        }

        //main函数
        VisitorFuncDef.visitMainFuncDef(this.mainFuncDef);
    }
}