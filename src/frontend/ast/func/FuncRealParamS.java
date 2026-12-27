package frontend.ast.func;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.Exp;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;

import java.util.ArrayList;

public class FuncRealParamS extends Node {
    public FuncRealParamS() {
        super(SyntaxType.FUNC_REAL_PARAM_S);
    }

    /*
    Part1:语法分析部分
     */
    public void parse() {
        //exp
        this.addNode(new Exp());
        //,
        while (getPresentTokenType().equals(TokenType.COMMA)) {
            this.addNode(new TokenNode());
            //exp
            this.addNode(new Exp());
        }
    }

    /*
    Part2:语义分析部分
     */
    public void visit() {
        super.visit();
    }

    public ArrayList<Exp> getActualParams() {
        //用于读取实参
        ArrayList<Exp> params = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof Exp) {
                params.add((Exp) child);
            }
        }

        return params;
    }
}
