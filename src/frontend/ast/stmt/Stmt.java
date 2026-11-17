package frontend.ast.stmt;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.block.Block;
import frontend.ast.exp.Cond;
import frontend.ast.exp.Exp;
import frontend.ast.exp.LVal;
import frontend.ast.token.StringConst;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import frontend.parser.SyntaxCheck;
import midend.symbol.DataType;
import midend.symbol.SymbolManager;
import frontend.ast.value.Number;
import midend.symbol.ValueSymbol;

import java.util.ArrayList;
import java.util.HashSet;

public class Stmt extends Node {

    public enum StmtType {
        BlockStmt,
        IfStmt,
        WhileStmt,
        SwitchStmt,
        AssignStmt,
        ReturnStmt,
        ExpStmt,
        BreakStmt,
        ContinueStmt,
        PrintStmt,
    }

    private StmtType stmtType;

    public Stmt() {
        super(SyntaxType.STMT);
    }

    public void parse() {
        switch (getPresentTokenType()) {
            case LBRACE -> this.parseBlockStmt();
            case IFTK -> this.parseIfStmt();
            case WHILETK -> this.parseWhileStmt();
            case SWITCHTK -> this.parseSwitchStmt();
            case BREAKTK -> this.parseBreakStmt();
            case CONTINUETK -> this.parseContinueStmt();
            case RETURNTK -> this.parseReturnStmt();
            case PRINTFTK -> this.parsePrintStmt();
            case SEMICN -> this.parseExpStmt();
            default -> {
                this.setBackPoint();
                this.stopRecordError();
                Node node = new Exp();
                node.parse();

                if (getPresentTokenType().equals(TokenType.ASSIGN)) {
                    goBackPoint();
                    this.resumeRecordError();
                    this.parseAssignStmt();
                } else {
                    goBackPoint();
                    this.resumeRecordError();
                    this.parseExpStmt();
                }
            }
        }
    }

    private void parseBlockStmt() {
        stmtType = StmtType.BlockStmt;
        this.addNode(new Block());
    }

    private void parseIfStmt() {
        stmtType = StmtType.IfStmt;
        //if
        this.addNode(new TokenNode());
        //(
        this.addNode(new TokenNode());
        //Cond
        this.addNode(new Cond());
        //)
        if (getPresentTokenType().equals(TokenType.RPARENT)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissRParentError();
        }
        //stmt
        this.addNode(new Stmt());
        if (getPresentTokenType().equals(TokenType.ELSETK)) {
            //else
            this.addNode(new TokenNode());
            //Stmt
            this.addNode(new Stmt());
        }
    }

    private void parseWhileStmt() {
        stmtType = StmtType.WhileStmt;
        //while
        this.addNode(new TokenNode());
        //(
        this.addNode(new TokenNode());
        //Cond
        this.addNode(new Cond());
        //)
        if (getPresentTokenType().equals(TokenType.RPARENT)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissRParentError();
        }
        //stmt
        this.addNode(new Stmt());
    }

    private void parseSwitchStmt() {
        stmtType = StmtType.SwitchStmt;
        //switch
        this.addNode(new TokenNode());
        //(
        this.addNode(new TokenNode());
        //Exp
        this.addNode(new Exp());
        //)
        if (getPresentTokenType().equals(TokenType.RPARENT)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissRParentError();
        }
        //{
        this.addNode(new TokenNode());
        //case_stmt
        while (!getPresentTokenType().equals(TokenType.RBRACE)) {
            this.addNode(new CaseStmt());
        }
        //}
        this.addNode(new TokenNode());
    }

    private void parseBreakStmt() {
        stmtType = StmtType.BreakStmt;
        //break
        this.addNode(new TokenNode());
        // ;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    private void parseContinueStmt() {
        stmtType = StmtType.ContinueStmt;
        //continue
        this.addNode(new TokenNode());
        // ;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    private void parseReturnStmt() {
        stmtType = StmtType.ReturnStmt;
        //return
        this.addNode(new TokenNode());
        if (SyntaxCheck.isExpStart(getPresentTokenType())) {
            //exp
            this.addNode(new Exp());
        }
        // ;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    private void parsePrintStmt() {
        stmtType = StmtType.PrintStmt;
        //printf
        this.addNode(new TokenNode());
        // (
        this.addNode(new TokenNode());
        //StringConst
        this.addNode(new StringConst());

        while (getPresentTokenType().equals(TokenType.COMMA)) {
            //,
            this.addNode(new TokenNode());
            //exp
            this.addNode(new Exp());
        }
        //)
        if (getPresentTokenType().equals(TokenType.RPARENT)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissRParentError();
        }

        //;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    private void parseExpStmt() {
        stmtType = StmtType.ExpStmt;
        if (SyntaxCheck.isExpStart(getPresentTokenType())) {
            //exp
            this.addNode(new Exp());
        }
        //;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    private void parseAssignStmt() {
        stmtType = StmtType.AssignStmt;
        //lval
        this.addNode(new LVal());
        //=
        this.addNode(new TokenNode());
        //exp
        this.addNode(new Exp());
        //;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    @Override
    public void visit() {
        //记录进入状态
        if (stmtType == StmtType.WhileStmt) {
            SymbolManager.enterLoop();
        } else if (stmtType == StmtType.SwitchStmt) {
            SymbolManager.enterSwitch();
        }

        //作用域切换并完成子节点遍历
        for (Node child : components) {
            if (child instanceof Block) {
                SymbolManager.enterScope();
                child.visit();
                SymbolManager.leaveScope();
            } else {
                child.visit();
            }
        }

        //根据stmt类型进行语义检查
        if (stmtType == StmtType.AssignStmt) {
            //赋值语句类型
            if (!checkConstAssignment()) {
                //先检查是不是变量，再进行下一步检测
                checkAssignment();
            }

        } else if (stmtType == StmtType.ReturnStmt) {
            //返回语句类型
            checkReturnType();

        } else if (stmtType == StmtType.SwitchStmt) {
            //switch语句类型
            checkSwitchType();
            checkDuplicateCases();

        } else if (stmtType == StmtType.PrintStmt) {
            //printf语句类型
            checkPrintfType();

        } else if (stmtType == StmtType.BreakStmt || stmtType == StmtType.ContinueStmt) {
            //break或continue语句类型
            checkBreakContinue();

        }

        // 子节点分析完成后，恢复外层状态
        if (stmtType == StmtType.WhileStmt) {
            SymbolManager.leaveLoop();
        } else if (stmtType == StmtType.SwitchStmt) {
            SymbolManager.leaveSwitch();
        }
    }

    /*
    Part3:检查各个组分的语义是否正确
     */
    private void checkAssignment() {
        LVal left = (LVal) components.get(0);
        Exp right = (Exp) components.get(2);

        DataType leftType = left.getDataType();
        DataType rightType = right.getDataType();

        // 子表达式已经出错，不因此追加类型错误
        if (leftType == DataType.ERROR || rightType == DataType.ERROR) {
            return;
        }

        if (leftType != rightType) {
            TokenNode assign = (TokenNode) components.get(1);
            //e类错误：赋值语句左右类型不同
            addSemanticError(assign.getLine(), 'e');
        }
    }

    private boolean checkConstAssignment() {
        //检查是否给常量赋值
        LVal left = (LVal) components.get(0);
        ValueSymbol symbol = left.getSymbol();

        // 左值未定义或不是变量时，前面已经报错
        if (symbol == null) {
            return false;
        }

        if (symbol.isConst()) {
            //h类错误：给常量类型重新赋值
            addSemanticError(left.getLine(), 'h');
            return true;
        }

        return false;
    }

    private void checkReturnType() {
        //保存当前函数的返回类型
        DataType expectedType = SymbolManager.getCurrentReturnType();

        if (expectedType == DataType.ERROR) {
            //已经出错不再检查
            return;
        }

        //提取return后面的exp
        Exp returnExp = null;
        for (Node child : components) {
            if (child instanceof Exp) {
                returnExp = (Exp) child;
                break;
            }
        }
        if (returnExp == null) {
            //不带表达式的 return，本方法不报错（疑似不用考虑）
            return;
        }

        //提取预期返回类型
        TokenNode returnToken = (TokenNode) components.get(0);

        if (expectedType == DataType.VOID) {
            //f类错误：预期是void，但是仍然有返回值的表达式
            addSemanticError(returnToken.getLine(), 'f');
            return;
        }

        //如果宇奇返回类型不是void，则进行下一步检测
        DataType actualType = returnExp.getDataType();
        if (actualType == DataType.ERROR) {
            return;
        }
        if (actualType != expectedType) {
            //e类错误：返回值类型和预期返回类型不一致
            addSemanticError(returnToken.getLine(), 'e');
        }
    }

    private void checkSwitchType() {
        //提取exp，然后计算出表达式类型
        Exp expression = (Exp) components.get(2);
        DataType switchType = expression.getDataType();

        if (switchType == DataType.ERROR) {
            //前面已经报错，这里不再重复报错
            return;
        }

        if (switchType != DataType.INT && switchType != DataType.CHAR) {
            //e类错误：switch表达式类型既不是int，也不是char
            addSemanticError(expression.getLine(), 'e');
            return;
        }

        for (Node child : components) {
            if (child instanceof CaseStmt) {
                //检查每个caseNumber是不是和前面的exp类型相同
                CaseStmt caseStmt = (CaseStmt) child;
                Number number = caseStmt.getCaseNumber();


                if (number == null) {
                    //default分支，不一定在最后
                    continue;
                }

                DataType caseType = number.getDataType();
                if (caseType != DataType.ERROR && caseType != switchType) {
                    //e类错误：switch表达式类型和caseNumber类型不一致
                    addSemanticError(number.getLine(), 'e');
                }
            }
        }
    }

    private void checkDuplicateCases() {
        HashSet<Integer> caseValues = new HashSet<>();
        boolean hasDefault = false;

        for (Node child : components) {
            if (!(child instanceof CaseStmt)) {
                continue;
            }

            CaseStmt caseStmt = (CaseStmt) child;
            Number number = caseStmt.getCaseNumber();

            if (number == null) {
                // default 分支
                if (hasDefault) {
                    //n类错误：出现了多个default
                    addSemanticError(caseStmt.getLine(), 'n');
                }
                hasDefault = true;
            } else {
                // case 分支
                int value = number.getValue();
                if (!caseValues.add(value)) {
                    //n类错误：出现了重复的caseNumber
                    addSemanticError(caseStmt.getLine(), 'n');
                }
            }
        }
    }

    private void checkPrintfType() {
        StringConst string = (StringConst) components.get(2);

        ArrayList<DataType> expectedTypes = getPrintfTypes(string.getTokenString());

        ArrayList<Exp> actualParams = new ArrayList<>();
        for (Node child : components) {
            if (child instanceof Exp) {
                actualParams.add((Exp) child);
            }
        }

        if (expectedTypes.size() != actualParams.size()) {
            //l类错误：格式字符与表达式个数不匹配
            TokenNode printfToken = (TokenNode) components.get(0);
            addSemanticError(printfToken.getLine(), 'l');
            return;
        }

        for (int i = 0; i < actualParams.size(); i++) {
            Exp argument = actualParams.get(i);
            DataType actualType = argument.getDataType();

            if (actualType == DataType.ERROR) {
                //内部已经出错，不因此追加类型错误
                continue;
            }

            if (actualType != expectedTypes.get(i)) {
                //e类错误：格式符与对应参数类型不一致
                addSemanticError(argument.getLine(), 'e');
                return;
            }
        }
    }

    private ArrayList<DataType> getPrintfTypes(String format) {
        //获取格式符的类型
        ArrayList<DataType> types = new ArrayList<>();

        for (int i = 0; i < format.length() - 1; i++) {
            if (format.charAt(i) != '%') {
                continue;
            }

            char next = format.charAt(i + 1);
            if (next == 'd') {
                // \d int类型
                types.add(DataType.INT);
                i++;
            } else if (next == 'c') {
                // \c char类型
                types.add(DataType.CHAR);
                i++;
            } else if (next == 's') {
                // \s string类型
                types.add(DataType.CHAR_ARRAY);
                i++;
            }
        }

        return types;
    }

    private void checkBreakContinue() {
        TokenNode keyword = (TokenNode) components.get(0);

        if (stmtType == StmtType.BreakStmt) {
            if (!SymbolManager.canBreak()) {
                //m类错误：在非循环块或者非switch块中使用break
                addSemanticError(keyword.getLine(), 'm');
            }
        } else if (stmtType == StmtType.ContinueStmt) {
            if (!SymbolManager.canContinue()) {
                //m类错误，在非循环块中使用continue
                addSemanticError(keyword.getLine(), 'm');
            }
        }
    }

    public boolean isReturnStmt() {
        return stmtType == StmtType.ReturnStmt;
    }

    //给Visitor生成器提供的接口
    public StmtType getStmtType() {
        //获取的语句的种类
        return stmtType;
    }

    public Exp getReturnExp() {
        //获取return语句
        for (Node child : components) {
            if (child instanceof Exp) {
                return (Exp) child;
            }
        }

        //没有返回表达式
        return null;
    }

    public LVal getAssignLVal() {
        //获取被赋值的LVal
        return (LVal) components.get(0);
    }

    public Exp getAssignExp() {
        //获取赋值用的Exp
        return (Exp) components.get(2);
    }

    public Block getBlockStmtBlock() {
        //获取BlockStmt
        return (Block) components.get(0);
    }

    public Exp getExpStmtExp() {
        //获取ExpStmt。空语句返回 null
        for (Node child : components) {
            if (child instanceof Exp) {
                return (Exp) child;
            }
        }
        return null;
    }

    public StringConst getPrintStmtStringConst() {
        //获取printf的字符串
        return (StringConst) components.get(2);
    }

    public ArrayList<Exp> getPrintStmtExpList() {
        //获取printf的格式字符
        ArrayList<Exp> expressions = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof Exp) {
                expressions.add((Exp) child);
            }
        }

        return expressions;
    }

    public Cond getCondition() {
        //获取if和while的条件
        for (Node child : components) {
            if (child instanceof Cond) {
                return (Cond) child;
            }
        }
        throw new IllegalStateException("当前语句没有条件");
    }


    public Stmt getBodyStmt() {
        //获取if的then语句，或while的循环体
        for (Node child : components) {
            if (child instanceof Stmt) {
                return (Stmt) child;
            }
        }

        throw new IllegalStateException("当前语句没有主体语句");
    }

    public Stmt getElseStmt() {
        //if的else语句，没有则返回null
        int count = 0;

        for (Node child : components) {
            if (child instanceof Stmt) {
                count++;
                if (count == 2) {
                    return (Stmt) child;
                }
            }
        }

        return null;
    }

    public Exp getSwitchExp() {
        //获取switch的exp
        return (Exp) components.get(2);
    }

    public ArrayList<CaseStmt> getCaseStmts() {
        //获取switch的casestmt
        ArrayList<CaseStmt> cases = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof CaseStmt) {
                cases.add((CaseStmt) child);
            }
        }

        return cases;
    }
}
