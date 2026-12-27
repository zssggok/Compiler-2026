package frontend.ast.exp;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import frontend.ast.value.Number;
import midend.symbol.DataType;

public class PrimaryExp extends Node {
    private DataType dataType = DataType.ERROR;

    public PrimaryExp() {
        super(SyntaxType.PRIMARY_EXP);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        if (getPresentTokenType().equals(TokenType.LPARENT)) {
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
        } else if (getPresentTokenType().equals(TokenType.INTCON) ||
                    getPresentTokenType() == TokenType.CHARCON) {
            //number
            this.addNode(new Number());
        } else {
            //lval
            this.addNode(new LVal());
        }
    }


    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();

        Node first = components.get(0);

        if (first instanceof LVal) {
            LVal lval = (LVal) first;
            dataType = lval.getDataType();
        } else if (first instanceof Number) {
            Number number = (Number) first;
            dataType = number.getDataType();
        } else {
            Exp exp = (Exp) components.get(1);
            dataType = exp.getDataType();
        }
    }

    public DataType getDataType() {
        return dataType;
    }

    public int calculateConstValue() {
        Node first = components.get(0);

        if (first instanceof Number) {
            return ((Number) first).getValue();
        } else if (first instanceof LVal) {
            return ((LVal) first).calculateConstValue();
        } else {
            // '(' Exp ')'
            Exp exp = (Exp) components.get(1);
            return exp.calculateConstValue();
        }
    }
}
