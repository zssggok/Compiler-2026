package frontend.ast.func;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import midend.symbol.ValueSymbol;

import java.util.ArrayList;

public class FuncFormalParamS extends Node {
    private final ArrayList<ValueSymbol> formalParams = new ArrayList<>();

    public FuncFormalParamS() {
        super(SyntaxType.FUNC_FORMAL_PARAM_S);
    }

    /*
    Part1:语法恩熙部分
     */
    @Override
    public void parse() {
        //func_f_param
        this.addNode(new FuncFormalParam());
        //,
        while (getPresentTokenType().equals(TokenType.COMMA)) {
            this.addNode(new TokenNode());
            //func_f_param
            this.addNode(new FuncFormalParam());
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        formalParams.clear();

        for (Node child : components) {
            child.visit();

            if (child instanceof FuncFormalParam) {
                FuncFormalParam param = (FuncFormalParam) child;
                formalParams.add(param.getSymbol());
            }
        }
    }

    public ArrayList<ValueSymbol> getFormalParams() {
        return formalParams;
    }
}
