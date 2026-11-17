package midend.visit;

import frontend.ast.exp.Cond;
import frontend.ast.exp.Exp;
import frontend.ast.stmt.CaseStmt;
import frontend.ast.stmt.Stmt;
import frontend.ast.token.StringConst;
import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.constant.IrConstantString;
import midend.llvm.instr.*;
import midend.llvm.instr.io.PrintCharInstr;
import midend.llvm.instr.io.PrintIntInstr;
import midend.llvm.instr.io.PrintStringInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrLoop;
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
                    case 'd' -> IrBuilder.addInstr(new PrintIntInstr(argument));
                    case 'c' -> IrBuilder.addInstr(new PrintCharInstr(argument));
                    case 's' -> IrBuilder.addInstr(new PrintStringInstr(argument));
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
            IrConstantString string = IrBuilder.createStringConstant(text.toString());

            //put_string 接收 i8*，因此先取首元素地址
            GepInstr address = new GepInstr(IrBuilder.getLocalVarName(), string, new IrConstantInt(0));
            IrBuilder.addInstr(address);
            IrBuilder.addInstr(new PrintStringInstr(address));
        }
    }

    private static void visitIfStmt(Stmt stmt) {
        Cond cond = stmt.getCondition();
        Stmt thenStmt = stmt.getBodyStmt();
        Stmt elseStmt = stmt.getElseStmt();

        IrBasicBlock thenBlock = IrBuilder.createBasicBlock();
        IrBasicBlock followBlock = IrBuilder.createBasicBlock();
        IrBasicBlock elseBlock = (elseStmt == null) ? followBlock : IrBuilder.createBasicBlock();

        // 条件生成器负责生成条件跳转
        VisitorExp.visitCond(cond, thenBlock, elseBlock);

        // then 分支
        IrBuilder.setCurrentBasicBlock(thenBlock);
        visitStmt(thenStmt);
        jumpIfNotTerminated(followBlock);

        // else 分支
        if (elseStmt != null) {
            IrBuilder.setCurrentBasicBlock(elseBlock);
            visitStmt(elseStmt);
            jumpIfNotTerminated(followBlock);
        }

        // 后续指令从汇合块开始生成
        IrBuilder.setCurrentBasicBlock(followBlock);
    }

    private static void visitWhileStmt(Stmt stmt) {
        Cond cond = stmt.getCondition();
        Stmt bodyStmt = stmt.getBodyStmt();

        IrBasicBlock condBlock = IrBuilder.createBasicBlock();
        IrBasicBlock bodyBlock = IrBuilder.createBasicBlock();
        IrBasicBlock followBlock = IrBuilder.createBasicBlock();

        //从当前路径进入条件块
        jumpIfNotTerminated(condBlock);

        // 记录本层循环的 break、continue 目标
        IrBuilder.enterLoop(new IrLoop(condBlock, bodyBlock, followBlock));

        //条件成立进入循环体，否则离开循环
        IrBuilder.setCurrentBasicBlock(condBlock);
        VisitorExp.visitCond(cond, bodyBlock, followBlock);

        //生成循环体
        IrBuilder.setCurrentBasicBlock(bodyBlock);
        visitStmt(bodyStmt);

        // 循环体正常执行结束，重新判断条件
        jumpIfNotTerminated(condBlock);

        // 恢复外层循环的跳转目标
        IrBuilder.leaveLoop();
        IrBuilder.setCurrentBasicBlock(followBlock);
    }

    private static void visitBreakStmt() {
        IrBuilder.addInstr(new JumpInstr(IrBuilder.getBreakTarget()));
    }

    private static void visitContinueStmt() {
        IrBuilder.addInstr(new JumpInstr(IrBuilder.getContinueTarget()));
    }

    private static void jumpIfNotTerminated(IrBasicBlock target) {
        if (!VisitorBlock.isCurrentBlockTerminated()) {
            IrBuilder.addInstr(new JumpInstr(target));
        }
    }

    private static void visitSwitchStmt(Stmt stmt) {
        IrValue switchValue = VisitorExp.visitExp(stmt.getSwitchExp());
        switchValue = IrTypeConverter.convert(switchValue, IrBaseType.INT32);

        ArrayList<CaseStmt> cases = stmt.getCaseStmts();

        ArrayList<IrBasicBlock> bodyBlocks = new ArrayList<>();
        IrBasicBlock defaultBlock = null;

        for (CaseStmt caseStmt : cases) {
            IrBasicBlock bodyBlock = IrBuilder.createBasicBlock();
            bodyBlocks.add(bodyBlock);
            if (caseStmt.getCaseNumber() == null) {
                defaultBlock = bodyBlock;
            }
        }

        IrBasicBlock followBlock = IrBuilder.createBasicBlock();
        if (defaultBlock == null) {
            defaultBlock = followBlock;
        }

        IrBuilder.enterSwitch(followBlock);

        // 第一部分：生成匹配入口的比较链
        for (int i = 0; i < cases.size(); i++) {
            Number caseNumber = cases.get(i).getCaseNumber();

            // default 不参与比较
            if (caseNumber == null) {
                continue;
            } else {
                IrValue caseValue = new IrConstantInt(caseNumber.getValue());

                CompareInstr compare = new CompareInstr(IrBuilder.getLocalVarName(), "==", switchValue, caseValue);
                IrBuilder.addInstr(compare);

                IrBasicBlock nextCheckBlock = IrBuilder.createBasicBlock();

                IrBuilder.addInstr(new BranchInstr(compare, bodyBlocks.get(i), nextCheckBlock));

                IrBuilder.setCurrentBasicBlock(nextCheckBlock);
            }
        }

        // 所有 case 都不匹配，进入 default 或离开 switch
        jumpIfNotTerminated(defaultBlock);

        // 第二部分：按源码顺序生成各分支的语句体
        for (int i = 0; i < cases.size(); i++) {
            IrBuilder.setCurrentBasicBlock(bodyBlocks.get(i));

            for (Stmt statement : cases.get(i).getStmts()) {
                if (VisitorBlock.isCurrentBlockTerminated()) {
                    break;
                }
                visitStmt(statement);
            }

            //没有 break/continue/return，就贯穿到下一个分支
            IrBasicBlock nextBody = (i + 1 < cases.size()) ? bodyBlocks.get(i + 1) : followBlock;

            jumpIfNotTerminated(nextBody);
        }
        IrBuilder.leaveSwitch();

        IrBuilder.setCurrentBasicBlock(followBlock);
    }

}