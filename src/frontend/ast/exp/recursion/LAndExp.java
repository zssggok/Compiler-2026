package frontend.ast.exp.recursion;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;

public class LAndExp extends Node {
    private DataType dataType =  DataType.ERROR;

    public LAndExp() {
        super(SyntaxType.LAND_EXP);
    }

    @Override
    public void parse() {
        this.addNode(new EqExp());

        while (getPresentTokenType() == TokenType.AND) {

            LAndExp left = new LAndExp();
            left.components.addAll(this.components);

            this.components.clear();
            this.components.add(left);

            this.addNode(new TokenNode());
            this.addNode(new EqExp());
        }
    }

    @Override
    public void visit() {
        //遍历子节点
        super.visit();

        if (components.size() == 1) {
            //没有&&运算，保留原来的类型
            EqExp operand = (EqExp) components.get(0);
            dataType = operand.getDataType();
            return;
        }

        LAndExp left = (LAndExp) components.get(0);
        TokenNode operator = (TokenNode) components.get(1);
        EqExp right = (EqExp) components.get(2);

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

        dataType = DataType.INT;
    }

    public DataType getDataType() {
        return dataType;
    }

}