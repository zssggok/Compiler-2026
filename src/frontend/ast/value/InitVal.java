package frontend.ast.value;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.Exp;
import frontend.ast.token.StringConst;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.DataType;

import java.util.ArrayList;

public class InitVal extends Node {
    public InitVal() {
        super(SyntaxType.INIT_VAL);
    }

    /*
    Part1:语法分析部分
     */
    public void parse() {
        // {...} 形式的初值
        if (getPresentTokenType().equals(TokenType.LBRACE)) {
            // {
            this.addNode(new TokenNode());
            //value
            if (!getPresentTokenType().equals(TokenType.RBRACE)) {
                //ConstExp
                this.addNode(new Exp());
                while (getPresentTokenType().equals(TokenType.COMMA)) {
                    //,
                    this.addNode(new TokenNode());
                    //Exp
                    this.addNode(new Exp());
                }
            }
            // }
            this.addNode(new TokenNode());
        }
        else if (getPresentTokenType().equals(TokenType.STRCON)) {
            //StringConst
            this.addNode(new StringConst());
        }
        else {
            //ConstExp
            this.addNode(new Exp());
        }
    }

    /*
    Part2:语义分析部分
     */
    public void visit() {
        super.visit();
    }

    public void checkType(DataType expectedType) {
        for (Node child : components) {
            if (child instanceof Exp) {
                Exp expression = (Exp) child;
                DataType actualType = expression.getDataType();

                if (actualType != DataType.ERROR && actualType != expectedType) {
                    //e类错误:定义初始化的类型和声明的类型不同
                    addSemanticError(expression.getLine(), 'e');
                }
            } else if (child instanceof StringConst) {
                StringConst string = (StringConst) child;

                if (expectedType != DataType.CHAR) {
                    //e类错误:定义初始化的类型和声明的类型不同
                    addSemanticError(string.getLine(), 'e');
                }
            }
        }
    }

    public ArrayList<Integer> calculateConstValues() {
        ArrayList<Integer> values = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof Exp) {
                Exp exp = (Exp) child;
                values.add(exp.calculateConstValue());

            } else if (child instanceof StringConst) {
                return ((StringConst) child).getByteValues();
            }
        }

        return values;
    }
}
