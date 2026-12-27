package frontend.ast.exp.recursion;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.UnaryExp;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;

public class MulExp extends Node {
    private DataType dataType = DataType.ERROR;

    public MulExp() {
        super(SyntaxType.MUL_EXP);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        this.addNode(new UnaryExp());

        while (getPresentTokenType() == TokenType.MULT ||
                getPresentTokenType() == TokenType.DIV ||
                getPresentTokenType() == TokenType.MOD) {
            //MulExp
            MulExp left = new MulExp();
            left.components.addAll(this.components);
            this.components.clear();
            this.components.add(left);
            //* or / or %
            this.addNode(new TokenNode());
            //UnaryExp
            this.addNode(new UnaryExp());
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();

        if (components.size() == 1) {
            UnaryExp operand = (UnaryExp) components.get(0);
            dataType = operand.getDataType();
            return;
        } else {
            MulExp left = (MulExp) components.get(0);
            TokenNode operator = (TokenNode) components.get(1);
            UnaryExp right = (UnaryExp) components.get(2);

            DataType leftType = left.getDataType();
            DataType rightType = right.getDataType();

            if (leftType == DataType.ERROR || rightType == DataType.ERROR) {
                //子表达式已经出错，不因此追加类型错误
                return;
            }

            if (leftType != rightType) {
                //e类错误:左右类型不匹配
                addSemanticError(operator.getLine(), 'e');
                return;
            }

            dataType = leftType;
        }


    }

    public DataType getDataType() {
        return dataType;
    }

    public int calculateConstValue() {
        if (components.size() == 1) {
            UnaryExp operand = (UnaryExp) components.get(0);
            return operand.calculateConstValue();
        } else {
            MulExp left = (MulExp) components.get(0);
            TokenNode operator = (TokenNode) components.get(1);
            UnaryExp right = (UnaryExp) components.get(2);

            int leftValue = left.calculateConstValue();
            int rightValue = right.calculateConstValue();

            int result;
            if (operator.getToken().getType() == TokenType.MULT) {
                result = leftValue * rightValue;
            } else if (operator.getToken().getType() == TokenType.DIV) {
                result = leftValue / rightValue;
            } else if (operator.getToken().getType() == TokenType.MOD) {
                result = leftValue % rightValue;
            } else {
                throw new IllegalStateException("非法乘除模运算符");
            }

            return dataType == DataType.CHAR ? result & 0xFF : result;
        }
    }
}
