package midend.visit;

import frontend.ast.exp.Exp;
import frontend.ast.stmt.CaseStmt;
import frontend.ast.stmt.Stmt;
import frontend.ast.token.StringConst;
import midend.llvm.IrBuilder;
import midend.llvm.value.IrValue;
import frontend.ast.value.Number;

import java.util.ArrayList;

public class VisitorStmt {
    public static void visitStmt(Stmt stmt) {
        switch (stmt.getStmtType()) {
            case ReturnStmt -> visitReturnStmt(stmt);
            case BlockStmt -> visitBlockStmt(stmt);
            case ExpStmt -> visitExpStmt(stmt);
            case AssignStmt -> visitAssignStmt(stmt);
            case PrintStmt -> visitPrintStmt(stmt);
            case IfStmt -> visitIfStmt(stmt);
            case WhileStmt -> visitWhileStmt(stmt);
            case BreakStmt -> visitBreakStmt();
            case ContinueStmt -> visitContinueStmt();
            case SwitchStmt -> visitSwitchStmt(stmt);
            default -> throw new UnsupportedOperationException("尚未实现该语句生成：" + stmt.getStmtType());
        }
    }

    //处理return类型的语句
    private static void visitReturnStmt(Stmt stmt) {
        Exp exp = stmt.getReturnExp();
        IrBuilder.returnValue(exp == null ? null : VisitorExp.visitExp(exp));
    }

    //处理block类型语句
    private static void visitBlockStmt(Stmt stmt) {
        VisitorBlock.visitBlock(stmt.getBlockStmtBlock());
    }

    //处理exp类型语句
    private static void visitExpStmt(Stmt stmt) {
        Exp exp = stmt.getExpStmtExp();

        if (exp != null) {
            //非空语句
            VisitorExp.visitExp(exp);
        }
    }

    //处理赋值类型语句
    private static void visitAssignStmt(Stmt stmt) {
        IrValue address = VisitorLVal.visitLValForAssign(stmt.getAssignLVal());
        IrValue value = VisitorExp.visitExp(stmt.getAssignExp());
        IrBuilder.store(address, value);
    }

    //处理print类型语句
    private static void visitPrintStmt(Stmt stmt) {
        StringConst stringConst = stmt.getPrintStmtStringConst();

        //去除两端的引号
        String raw = stringConst.getTokenString();
        String format = raw.substring(1, raw.length() - 1);

        //先计算全部实参
        ArrayList<IrValue> arguments = new ArrayList<>();
        for (Exp exp : stmt.getPrintStmtExpList()) {
            arguments.add(VisitorExp.visitExp(exp));
        }

        int argumentIndex = 0;
        StringBuilder text = new StringBuilder();

        for (int i = 0; i < format.length(); i++) {
            char ch = format.charAt(i);

            if (ch == '%') {
                printConstantText(text);
                text.setLength(0);
                char specifier = format.charAt(++i);
                IrValue argument = arguments.get(argumentIndex++);

                switch (specifier) {
                    case 'd' -> IrBuilder.printInt(argument);
                    case 'c' -> IrBuilder.printChar(argument);
                    case 's' -> IrBuilder.printString(argument);
                    default -> throw new IllegalStateException("非法的格式占位符：%" + specifier);
                }
            } else if (ch == '\\') {
                text.append("\\n");
                i++;
            } else {
                text.append(ch);
            }
        }
        printConstantText(text);
    }

    private static void printConstantText(StringBuilder text) {
        if (text.length() != 0) {
            IrBuilder.printText(text.toString());
        }
    }

    private static void visitIfStmt(Stmt stmt) {
        Stmt elseStmt = stmt.getElseStmt();
        IrBuilder.ifElse(VisitorExp.condition(stmt.getCondition()),
                () -> visitStmt(stmt.getBodyStmt()),
                elseStmt == null ? null : () -> visitStmt(elseStmt));
    }

    private static void visitWhileStmt(Stmt stmt) {
        IrBuilder.whileLoop(VisitorExp.condition(stmt.getCondition()), () -> visitStmt(stmt.getBodyStmt()));

        /*
         * 手动生成 while 的模板。使用时用下面的源码替换上面的 whileLoop 调用，
         * 并导入 midend.llvm.value.IrBasicBlock
         *
         * // 建立条件块、循环体块和退出块，从当前块进入条件块
         * IrBasicBlock condBlock = IrBuilder.createBasicBlock();
         * IrBasicBlock bodyBlock = IrBuilder.createBasicBlock();
         * IrBasicBlock exitBlock = IrBuilder.createBasicBlock();
         * IrBuilder.jumpIfOpen(condBlock);
         *
         * // break 去退出块，continue 回到条件块
         * IrBuilder.enterLoop(exitBlock, condBlock);
         *
         * // 条件成立进入循环体，否则退出
         * IrBuilder.setCurrentBasicBlock(condBlock);
         * VisitorExp.condition(stmt.getCondition()).emit(bodyBlock, exitBlock);
         *
         * // 将解析出来的循环体转换到 bodyBlock 中
         * IrBuilder.setCurrentBasicBlock(bodyBlock);
         * visitStmt(stmt.getBodyStmt());
         *
         * // 循环体正常执行完时回到条件块。
         * IrBuilder.jumpIfOpen(condBlock);
         *
         * IrBuilder.leaveLoop();
         * // 循环后的语句从退出块继续生成。
         * IrBuilder.setCurrentBasicBlock(exitBlock);
         */
    }

    private static void visitBreakStmt() {
        IrBuilder.breakLoopOrSwitch();
    }

    private static void visitContinueStmt() {
        IrBuilder.continueLoop();
    }

    private static void visitSwitchStmt(Stmt stmt) {
        IrValue selector = VisitorExp.visitExp(stmt.getSwitchExp());
        ArrayList<IrBuilder.SwitchCase> cases = new ArrayList<>();
        for (CaseStmt branch : stmt.getCaseStmts()) {
            Number number = branch.getCaseNumber();
            Integer label = number == null ? null : number.getValue();
            cases.add(new IrBuilder.SwitchCase(label, () -> visitCaseBody(branch)));
        }
        IrBuilder.switchOn(selector, cases);
    }

    private static void visitCaseBody(CaseStmt branch) {
        for (Stmt statement : branch.getStmts()) {
            if (IrBuilder.isCurrentBlockTerminated()) {
                break;
            }
            visitStmt(statement);
        }
    }
}
