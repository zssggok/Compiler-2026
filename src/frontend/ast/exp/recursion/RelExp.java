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

    @Override
    public void parse() {
        this.addNode(new AddExp());

        while (getPresentTokenType() == TokenType.LSS ||
                getPresentTokenType() == TokenType.GRE ||
                getPresentTokenType() == TokenType.LEQ ||
                getPresentTokenType() == TokenType.GEQ) {

            RelExp left = new RelExp();
            left.components.addAll(this.components);

            this.components.clear();
            this.components.add(left);

            this.addNode(new TokenNode());
            this.addNode(new AddExp());
        }
    }

    @Override
    public void visit() {
        super.visit();

        if (components.size() == 1) {
            AddExp operand = (AddExp) components.get(0);
            dataType = operand.getDataType();
            return;
        }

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

        dataType = DataType.INT;
    }

    public DataType getDataType() {
        return dataType;
    }
}