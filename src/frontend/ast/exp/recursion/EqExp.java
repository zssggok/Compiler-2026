package frontend.ast.exp.recursion;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;

public class EqExp extends Node {
    private DataType dataType =  DataType.ERROR;

    public EqExp() {
        super(SyntaxType.EQ_EXP);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        this.addNode(new RelExp());

        while (getPresentTokenType() == TokenType.EQL ||
                getPresentTokenType() == TokenType.NEQ) {
            //EqExp
            EqExp left = new EqExp();
            left.components.addAll(this.components);
            this.components.clear();
            this.components.add(left);
            //== or !=
            this.addNode(new TokenNode());
            //RelExp
            this.addNode(new RelExp());
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();

        if (components.size() == 1) {
            RelExp operand = (RelExp) components.get(0);
            dataType = operand.getDataType();
            return;
        } else {
            EqExp left = (EqExp) components.get(0);
            TokenNode operator = (TokenNode) components.get(1);
            RelExp right = (RelExp) components.get(2);

            DataType leftType = left.getDataType();
            DataType rightType = right.getDataType();

            if (leftType == DataType.ERROR || rightType == DataType.ERROR) {
                return;
            }

            if (leftType != rightType) {
                //e类错误:左右类型不匹配
                addSemanticError(operator.getLine(), 'e');
                return;
            }

            dataType = DataType.INT;
        }
    }

    public DataType getDataType() {
        return dataType;
    }
}