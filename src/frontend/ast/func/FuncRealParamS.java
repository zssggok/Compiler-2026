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

    public int getParamCount() {
        int count = 0;

        for (Node child : components) {
            if (child instanceof Exp) {
                count++;
            }
        }

        return count;
    }

    public ArrayList<Exp> getActualParams() {
        ArrayList<Exp> params = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof Exp) {
                params.add((Exp) child);
            }
        }

        return params;
    }
}
