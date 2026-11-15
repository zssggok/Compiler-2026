package frontend.ast.value;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.ConstExp;
import frontend.ast.token.StringConst;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;

import java.util.ArrayList;

public class ConstInitVal extends Node {
    public ConstInitVal() {
        super(SyntaxType.CONST_INIT_VAL);
    }

    public void parse() {
        if (getPresentTokenType().equals(TokenType.LBRACE)) {
            //{
            this.addNode(new TokenNode());
            if (!getPresentTokenType().equals(TokenType.RBRACE)) {
                //ConstExp
                this.addNode(new ConstExp());
                while (getPresentTokenType().equals(TokenType.COMMA)) {
                    //,
                    this.addNode(new TokenNode());
                    //constExp
                    this.addNode(new ConstExp());
                }

            }
            //}
            this.addNode(new TokenNode());
        }
        else if (getPresentTokenType().equals(TokenType.STRCON)) {
            //stringConst
            this.addNode(new StringConst());
        }
        else {
            //constExp
            this.addNode(new ConstExp());
        }
    }

    public void checkType(DataType expectedType) {
        for (Node child : components) {
            if (child instanceof ConstExp) {
                ConstExp expression = (ConstExp) child;
                DataType actualType = expression.getDataType();

                if (actualType != DataType.ERROR && actualType != expectedType) {
                    //e类错误：定义初始化的类型和声明的类型不同
                    addSemanticError(expression.getLine(), 'e');
                }
            } else if (child instanceof StringConst) {
                StringConst string = (StringConst) child;

                if (expectedType != DataType.CHAR) {
                    //e类错误：定义初始化的类型和声明的类型不同
                    addSemanticError(string.getLine(), 'e');
                }
            }
        }
    }

    public ArrayList<Integer> calculateConstValues() {
        ArrayList<Integer> values = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof ConstExp) {
                ConstExp exp = (ConstExp) child;
                values.add(exp.calculateConstValue());

            } else if (child instanceof StringConst) {
                return ((StringConst) child).getByteValues();
            }
        }

        return values;
    }
}
