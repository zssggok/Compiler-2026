package frontend.ast.exp.recursion;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;

public class LOrExp extends Node {
    private DataType dataType = DataType.ERROR;

    public LOrExp() {
        super(SyntaxType.LOR_EXP);
    }

    @Override
    public void parse() {
        this.addNode(new LAndExp());

        while (getPresentTokenType() == TokenType.OR) {
            LOrExp left = new LOrExp();

            left.components.addAll(this.components);

            this.components.clear();
            this.components.add(left);
            this.addNode(new TokenNode());
            this.addNode(new LAndExp());
        }
    }

    @Override
    public void visit() {
        //遍历子节点
        super.visit();

        if (components.size() == 1) {
            // 没有||运算，保留原来的类型
            LAndExp operand = (LAndExp) components.get(0);
            dataType = operand.getDataType();
            return;
        }

        LOrExp left = (LOrExp) components.get(0);
        TokenNode operator = (TokenNode) components.get(1);
        LAndExp right = (LAndExp) components.get(2);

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
