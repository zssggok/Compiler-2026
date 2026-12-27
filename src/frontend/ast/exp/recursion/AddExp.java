package frontend.ast.exp.recursion;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;

public class AddExp extends Node {
    private DataType dataType = DataType.ERROR;

    public AddExp() {
        super(SyntaxType.ADD_EXP);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        this.addNode(new MulExp());

        while (getPresentTokenType() == TokenType.PLUS ||
                getPresentTokenType() == TokenType.MINU) {
            //AddExp
            AddExp left = new AddExp();
            left.components.addAll(this.components);
            this.components.clear();
            this.components.add(left);
            //+ or -
            this.addNode(new TokenNode());
            //MulExp
            this.addNode(new MulExp());
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        //遍历子节点
        super.visit();

        if (components.size() == 1) {
            //只有一个节点，不需要考虑+带来的问题
            MulExp operand = (MulExp) components.get(0);
            dataType = operand.getDataType();
            return;
        } else {
            //提取左右两个节点
            AddExp left = (AddExp) components.get(0);
            TokenNode operator = (TokenNode) components.get(1);
            MulExp right = (MulExp) components.get(2);

            DataType leftType = left.getDataType();
            DataType rightType = right.getDataType();

            if (leftType == DataType.ERROR || rightType == DataType.ERROR) {
                //内部已经发生错误了，不重复报错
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
            //只有一个节点，没有运算
            MulExp operand = (MulExp) components.get(0);
            return operand.calculateConstValue();
        } else {
            AddExp left = (AddExp) components.get(0);
            TokenNode operator = (TokenNode) components.get(1);
            MulExp right = (MulExp) components.get(2);

            int leftValue = left.calculateConstValue();
            int rightValue = right.calculateConstValue();

            int result;
            if (operator.getToken().getType() == TokenType.PLUS) {
                result = leftValue + rightValue;
            } else if  (operator.getToken().getType() == TokenType.MINU) {
                result = leftValue - rightValue;
            } else {
                throw new IllegalStateException("非法加减运算符");
            }

            return dataType == DataType.CHAR ? result & 0xFF : result;
        }
    }
}
