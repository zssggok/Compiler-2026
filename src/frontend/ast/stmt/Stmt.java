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
import java.util.List;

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
    private Cond condition;
    private Stmt bodyStmt;
    private Stmt elseStmt;
    private Exp switchExp;
    private List<CaseStmt> caseStmts = List.of();
    private LVal assignLVal;
    private TokenNode assignToken;
    private Exp assignExp;

    public Stmt() {
        super(SyntaxType.STMT);
    }

    /*
    Part1:语法分析部分
     */
    @Override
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
                //采用回溯法分辨赋值语句和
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
        //解析Block语句
        stmtType = StmtType.BlockStmt;
        this.addNode(new Block());
    }

    private void parseIfStmt() {
        //解析If语句
        stmtType = StmtType.IfStmt;
        //if
        this.addNode(new TokenNode());
        //(
        this.addNode(new TokenNode());
        //Cond
        condition = new Cond();
        this.addNode(condition);
        //)
        if (getPresentTokenType().equals(TokenType.RPARENT)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissRParentError();
        }
        //stmt
        bodyStmt = new Stmt();
        this.addNode(bodyStmt);
        if (getPresentTokenType().equals(TokenType.ELSETK)) {
            //else
            this.addNode(new TokenNode());
            //Stmt
            elseStmt = new Stmt();
            this.addNode(elseStmt);
        }
    }

    private void parseWhileStmt() {
        //解析While语句
        stmtType = StmtType.WhileStmt;
        //while
        this.addNode(new TokenNode());
        //(
        this.addNode(new TokenNode());
        //Cond
        condition = new Cond();
        this.addNode(condition);
        //)
        if (getPresentTokenType().equals(TokenType.RPARENT)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissRParentError();
        }
        //stmt
        bodyStmt = new Stmt();
        this.addNode(bodyStmt);
    }

    private void parseSwitchStmt() {
        //解析Switch语句
        stmtType = StmtType.SwitchStmt;
        //switch
        this.addNode(new TokenNode());
        //(
        this.addNode(new TokenNode());
        //Exp
        switchExp = new Exp();
        this.addNode(switchExp);
        //)
        if (getPresentTokenType().equals(TokenType.RPARENT)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissRParentError();
        }
        //{
        this.addNode(new TokenNode());
        //case_stmt
        ArrayList<CaseStmt> cases = new ArrayList<>();
        while (!getPresentTokenType().equals(TokenType.RBRACE)) {
            CaseStmt caseStmt = new CaseStmt();
            this.addNode(caseStmt);
            cases.add(caseStmt);
        }
        caseStmts = List.copyOf(cases);
        //}
        this.addNode(new TokenNode());
    }

    private void parseBreakStmt() {
        //解析break语句
        stmtType = StmtType.BreakStmt;
        //break
        this.addNode(new TokenNode());
        //;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    private void parseContinueStmt() {
        //解析continue语句
        stmtType = StmtType.ContinueStmt;
        //continue
        this.addNode(new TokenNode());
        //;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    private void parseReturnStmt() {
        //解析return语句
        stmtType = StmtType.ReturnStmt;
        //return
        this.addNode(new TokenNode());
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

    private void parsePrintStmt() {
        //解析print语句
        stmtType = StmtType.PrintStmt;
        //printf
        this.addNode(new TokenNode());
        // (
        this.addNode(new TokenNode());
        //StringConst
        this.addNode(new StringConst());
        //参数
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
        //解析Exp语句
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
        //解析Assign语句
        stmtType = StmtType.AssignStmt;
        //lval
        assignLVal = new LVal();
        this.addNode(assignLVal);
        //=
        assignToken = new TokenNode();
        this.addNode(assignToken);
        //exp
        assignExp = new Exp();
        this.addNode(assignExp);
        //;
        if (getPresentTokenType().equals(TokenType.SEMICN)) {
            this.addNode(new TokenNode());
        } else {
            this.addMissSemicnError();
        }
    }

    /*
    Part2:语义分析部分
     */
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

    //检查各个语句的语义正确性
    private boolean checkConstAssignment() {
        //检查是否给常量赋值
        ValueSymbol symbol = assignLVal.getSymbol();

        // 左值未定义或不是变量时，前面已经报错
        if (symbol == null) {
            return false;
        }

        if (symbol.isConst()) {
            //h类错误：给常量类型重新赋值
            addSemanticError(assignLVal.getLine(), 'h');
            return true;
        }

        return false;
    }

    private void checkAssignment() {
        //检查赋值语句类型是否匹配
        DataType leftType = assignLVal.getDataType();
        DataType rightType = assignExp.getDataType();

        // 子表达式已经出错，不因此追加类型错误
        if (leftType == DataType.ERROR || rightType == DataType.ERROR) {
            return;
        }

        if (leftType != rightType) {
            //e类错误：赋值语句左右类型不同
            addSemanticError(assignToken.getLine(), 'e');
        }
    }

    private void checkReturnType() {
        //检查返回值类型和函数类型是否匹配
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
            //f类错误:预期是void，但是仍然有返回值的表达式
            addSemanticError(returnToken.getLine(), 'f');
            return;
        }

        //如果预期返回类型不是void，则进行下一步检测
        DataType actualType = returnExp.getDataType();
        if (actualType == DataType.ERROR) {
            return;
        }
        if (actualType != expectedType) {
            //e类错误:返回值类型和预期返回类型不一致
            addSemanticError(returnToken.getLine(), 'e');
        }
    }

    private void checkSwitchType() {
        //判断switch中exp的类型和case中number的类型是否一致
        //提取exp，然后计算出表达式类型
        Exp expression = switchExp;
        DataType switchType = expression.getDataType();

        if (switchType == DataType.ERROR) {
            //前面已经报错，这里不再重复报错
            return;
        }

        if (switchType != DataType.INT && switchType != DataType.CHAR) {
            //e类错误:switch表达式类型既不是int，也不是char
            addSemanticError(expression.getLine(), 'e');
            return;
        }

        for (CaseStmt caseStmt : caseStmts) {
            Number number = caseStmt.getCaseNumber();
            //default没有number
            if (number == null) continue;
            //判断case的类型和switch后面的类型是否一致
            DataType caseType = number.getDataType();
            if (caseType != DataType.ERROR && caseType != switchType) {
                //e类错误:switch语句中case的Number类型与switch表达式类型不一致
                addSemanticError(number.getLine(), 'e');
            }
        }
    }

    private void checkDuplicateCases() {
        //判断switch里面是否有重复的case number或者重复的default
        HashSet<Integer> caseValues = new HashSet<>();
        boolean hasDefault = false;

        for (CaseStmt caseStmt : caseStmts) {
            Number number = caseStmt.getCaseNumber();

            if (number == null) {
                // default 分支
                if (hasDefault) {
                    //n类错误:出现了多个default
                    addSemanticError(caseStmt.getLine(), 'n');
                }
                hasDefault = true;
            } else {
                // case 分支
                int value = number.getValue();
                if (!caseValues.add(value)) {
                    //n类错误:出现了重复的caseNumber
                    addSemanticError(caseStmt.getLine(), 'n');
                }
            }
        }
    }

    private void checkPrintfType() {
        //判断printf中格式字符和表达式是否匹配
        StringConst string = (StringConst) components.get(2);

        ArrayList<DataType> expectedTypes = getPrintfTypes(string.getTokenString());

        ArrayList<Exp> actualParams = new ArrayList<>();
        for (Node child : components) {
            if (child instanceof Exp) {
                actualParams.add((Exp) child);
            }
        }

        if (expectedTypes.size() != actualParams.size()) {
            //l类错误:格式字符与表达式个数不匹配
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
                //e类错误:格式符与对应参数类型不一致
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
        //检查break和continue是否出现在合适的位置
        TokenNode keyword = (TokenNode) components.get(0);

        if (stmtType == StmtType.BreakStmt) {
            if (!SymbolManager.canBreak()) {
                //m类错误:在非循环块或者非switch块中使用break
                addSemanticError(keyword.getLine(), 'm');
            }
        } else if (stmtType == StmtType.ContinueStmt) {
            if (!SymbolManager.canContinue()) {
                //m类错误:在非循环块中使用continue
                addSemanticError(keyword.getLine(), 'm');
            }
        }
    }

    public boolean isReturnStmt() {
        //由BlockItem调用,判断改Stmt是否为Return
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
        return assignLVal;
    }

    public Exp getAssignExp() {
        //获取用于赋值的表达式
        return assignExp;
    }

    public Block getBlockStmtBlock() {
        //获取BlockStmt
        return (Block) components.get(0);
    }

    public Exp getExpStmtExp() {
        //获取ExpStmt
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
        //获取condition语句
        return condition;
    }

    public Stmt getBodyStmt() {
        //获取主Stmt
        return bodyStmt;
    }

    public Stmt getElseStmt() {
        //获取else接着的Stmt
        return elseStmt;
    }

    public Exp getSwitchExp() {
        //获取Switch的Exp
        return switchExp;
    }

    public List<CaseStmt> getCaseStmts() {
        //获取CaseStmt
        return caseStmts;
    }
}
