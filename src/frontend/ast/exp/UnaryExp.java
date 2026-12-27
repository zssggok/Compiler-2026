package frontend.ast.exp;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.func.FuncRealParamS;
import frontend.ast.token.BType;
import frontend.ast.token.Ident;
import frontend.ast.token.TokenNode;
import frontend.ast.value.Number;
import frontend.lexer.TokenType;
import frontend.parser.SyntaxCheck;
import midend.symbol.DataType;
import midend.symbol.FuncSymbol;
import midend.symbol.Symbol;
import midend.symbol.SymbolManager;

import java.util.ArrayList;

public class UnaryExp extends Node {
    private DataType dataType = DataType.ERROR;
    private FuncSymbol functionSymbol;

    public UnaryExp() {
        super(SyntaxType.UNARY_EXP);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        if (SyntaxCheck.isFuncCallStart(getPresentTokenType(), peek(1).getType())) {
            //函数调用
            // Ident
            this.addNode(new Ident());
            // (
            this.addNode(new TokenNode());
            // 函数参数
            if (SyntaxCheck.isExpStart(getPresentTokenType())) {
                this.addNode(new FuncRealParamS());
            }
            //)
            if (getPresentTokenType().equals(TokenType.RPARENT)) {
                this.addNode(new TokenNode());
            } else {
                this.addMissRParentError();
            }
        } else if (SyntaxCheck.isUnaryOp(getPresentTokenType())) {
            //UnaryOp
            this.addNode(new UnaryOp());
            //UnaryExp
            this.addNode(new UnaryExp());
        } else if (SyntaxCheck.isCastStart(getPresentTokenType(), peek(1).getType())) {
            //强制类型转换
            //(
            this.addNode(new TokenNode());
            //Btype
            this.addNode(new BType());
            //)
            if (getPresentTokenType().equals(TokenType.RPARENT)) {
                this.addNode(new TokenNode());
            } else {
                this.addMissRParentError();
            }
            //UnaryExp
            this.addNode(new UnaryExp());
        } else {
            //基本表达式
            this.addNode(new PrimaryExp());
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        //遍历子节点
        super.visit();

        Node first = components.get(0);

        if (first instanceof PrimaryExp) {
            //基本表达式
            PrimaryExp primaryExp = (PrimaryExp) first;
            dataType = primaryExp.getDataType();

        } else if (first instanceof Ident) {
            //函数调用
            checkFunctionCall((Ident) first);

        } else if (first instanceof UnaryOp) {
            //一元运算符
            UnaryOp unaryOp = (UnaryOp) first;
            UnaryExp operand = (UnaryExp) components.get(1);
            DataType operandType = operand.getDataType();

            if (operandType == DataType.ERROR) {
                return;
            }

            if (unaryOp.getToken().getType() == TokenType.NOT) {
                dataType = DataType.INT;
            } else {
                dataType = operandType;
            }

        } else {
            //强制类型转换
            BType btype = (BType) components.get(1);
            //右括号缺失时，子节点数量会变化，因此取最后一个
            UnaryExp operand = (UnaryExp) components.get(components.size() - 1);

            if (operand.getDataType() == DataType.ERROR) {
                return;
            }

            dataType = btype.getDataType();
        }
    }

    private void checkFunctionCall(Ident ident) {
        int line = ident.getLine();

        //检查标识符是否合法
        Symbol found = SymbolManager.findSymbol(ident.getTokenString());
        if (found == null) {
            //c类错误:函数名字未定义
            addSemanticError(line, 'c');
            return;
        }
        if (!(found instanceof FuncSymbol)) {
            //e类错误:变量被当作函数调用
            addSemanticError(line, 'e');
            return;
        }

        //检查函数的参数列表
        this.functionSymbol = (FuncSymbol) found;

        ArrayList<Exp> actualParams = new ArrayList<>();
        for (Node child : this.components) {
            if (child instanceof FuncRealParamS) {
                //寻找实参列表
                FuncRealParamS params = (FuncRealParamS) child;
                actualParams = params.getActualParams();
                break;
            }
        }

        //检查参数数量是否对应
        if (actualParams.size() != this.functionSymbol.getParamCount()) {
            //d类错误:参数数量不同
            addSemanticError(line, 'd');
            return;
        }

        //检查参数的种类是否对应
        boolean hasError = false;
        for (int i = 0; i < actualParams.size(); i++) {
            DataType actualType = actualParams.get(i).getDataType(); //实参
            DataType formalType = DataType.fromSymbolType(this.functionSymbol.getFormalParam(i).getSymbolType()); //形参

            if (actualType == DataType.ERROR) {
                //实参内部已经出错，不因此追加参数类型错误
                hasError = true;
                continue;
            }

            if (actualType != formalType) {
                //e类错误：实参与形参类型不一致
                addSemanticError(line, 'e');
                return;
            }
        }

        if (!hasError) {
            dataType = DataType.fromSymbolType(this.functionSymbol.getSymbolType());
        }

    }

    public DataType getDataType() {
        return dataType;
    }



    public int calculateConstValue() {
        //先判断是不是那个最小的int值
        if (isMinIntLiteral()) {
            return Integer.MIN_VALUE;
        }
        Node first = components.get(0);

        if (first instanceof PrimaryExp) {
            return ((PrimaryExp) first).calculateConstValue();
        }
        else if (first instanceof UnaryOp) {
            UnaryOp operator = (UnaryOp) first;
            UnaryExp operand = (UnaryExp) components.get(1);
            int operandValue = operand.calculateConstValue();

            int result;
            if (operator.getToken().getType() == TokenType.PLUS) {
                result = operandValue;
            } else if (operator.getToken().getType() == TokenType.MINU) {
                result = -operandValue;
            } else {
                throw new IllegalStateException("常量表达式只支持一元正负号");
            }
            return dataType == DataType.CHAR ? result & 0xFF : result;
        }
        else {
            //类型转换
            UnaryExp operand = (UnaryExp) components.get(components.size() - 1);
            int result = operand.calculateConstValue();
            return dataType == DataType.CHAR ? result & 0xFF : result;
        }
    }

    public boolean isMinIntLiteral() {
        if (!(components.get(0) instanceof UnaryOp operator)
                || operator.getToken().getType() != TokenType.MINU) {
            return false;
        }

        UnaryExp operand = (UnaryExp) components.get(1);
        if (!(operand.components.get(0) instanceof PrimaryExp primary)
                || !(primary.getComponents().get(0) instanceof Number number)) {
            return false;
        }

        Long magnitude = number.getValueLong();
        return magnitude != null && -magnitude == Integer.MIN_VALUE;
    }

    //给Visitot提供的读取接口
    public FuncSymbol getFunctionSymbol() {
        return functionSymbol;
    }
}
