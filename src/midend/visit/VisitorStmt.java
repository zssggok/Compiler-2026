package midend.visit;

import frontend.ast.exp.Exp;
import frontend.ast.stmt.Stmt;
import midend.llvm.IrBuilder;
import midend.llvm.instr.ReturnInstr;
import midend.llvm.instr.StoreInstr;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

public class VisitorStmt {
    public static void visitStmt(Stmt stmt) {
        switch (stmt.getStmtType()) {
            case ReturnStmt -> visitReturnStmt(stmt);
            case BlockStmt -> visitBlockStmt(stmt);
            case ExpStmt -> visitExpStmt(stmt);
            case AssignStmt -> visitAssignStmt(stmt);
            default -> throw new UnsupportedOperationException("尚未实现该语句生成：" + stmt.getStmtType());
        }
    }

    //处理return类型的语句
    private static void visitReturnStmt(Stmt stmt) {
        //获取AST树中的ReturnExp结构
        Exp exp = stmt.getReturnExp();
        //获取当前函数的返回类型
        IrType returnType = IrBuilder.getCurrentFunction().getReturnType();

        //得到当前返回值的IrValue
        IrValue returnValue = null;
        if (exp != null) {
            returnValue = VisitorExp.visitExp(exp);
        }

        //再生成返回指令
        ReturnInstr returnInstr = new ReturnInstr(returnValue);
        IrBuilder.addInstr(returnInstr);
    }

    private static void visitBlockStmt(Stmt stmt) {
        VisitorBlock.visitBlock(stmt.getBlockStmtBlock());
    }

    private static void visitExpStmt(Stmt stmt) {
        Exp exp = stmt.getExpStmtExp();

        if (exp == null) {
            //空语句
            return;
        } else {
            VisitorExp.visitExp(exp);
        }
    }

    private static void visitAssignStmt(Stmt stmt) {
        //获取左侧地址
        IrValue address = VisitorLVal.visitLValForAssign(
                stmt.getAssignLVal()
        );

        //计算右侧表达式
        IrValue value = VisitorExp.visitExp(stmt.getAssignExp());

        //写入左侧地址
        StoreInstr store = new StoreInstr(value, address);
        IrBuilder.addInstr(store);
    }
}