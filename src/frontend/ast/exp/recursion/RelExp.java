package frontend.ast.exp.recursion;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;

public class RelExp extends Node {
    private DataType dataType = DataType.ERROR;

    public RelExp() {
        super(SyntaxType.REL_EXP);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        this.addNode(new AddExp());

        while (getPresentTokenType() == TokenType.LSS ||
                getPresentTokenType() == TokenType.GRE ||
                getPresentTokenType() == TokenType.LEQ ||
                getPresentTokenType() == TokenType.GEQ) {
            //RelExp
            RelExp left = new RelExp();
            left.components.addAll(this.components);
            this.components.clear();
            this.components.add(left);
            //< or > or <= or >=
            this.addNode(new TokenNode());
            //AddExp
            this.addNode(new AddExp());
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();

        if (components.size() == 1) {
            AddExp operand = (AddExp) components.get(0);
            dataType = operand.getDataType();
        } else {
            RelExp left = (RelExp) components.get(0);
            TokenNode operator = (TokenNode) components.get(1);
            AddExp right = (AddExp) components.get(2);

            DataType leftType = left.getDataType();
            DataType rightType = right.getDataType();

            if (leftType == DataType.ERROR || rightType == DataType.ERROR) {
                return;
            }

            if (leftType != rightType) {
                //e类错误：左右类型不匹配
                addSemanticError(operator.getLine(), 'e');
                return;
            }

            //比较运算的结果都是int
            dataType = DataType.INT;
        }
    }

    public DataType getDataType() {
        return dataType;
    }
}