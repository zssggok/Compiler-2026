package frontend.ast.token;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.lexer.Token;
import midend.symbol.DataType;

import java.util.ArrayList;

public class StringConst extends Node {
    private Token token;

    public StringConst() {
        super(SyntaxType.STRING_CONST);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        token = peek(0);
        readToken();
    }

    public Token getToken() {
        return token;
    }

    public String getTokenString() {
        return token.getOrigin();
    }

    public int getLine() {
        return token.getLine();
    }

    public ArrayList<Integer> getByteValues() {
        ArrayList<Integer> values = new ArrayList<>();
        String text = getTokenString();

        for (int i = 1; i < text.length() - 1; i++) {
            char ch = text.charAt(i);

            if (ch == '\\' && text.charAt(i + 1) == 'n') {
                values.add((int) '\n');
                i++;
            } else {
                values.add((int) ch);
            }
        }

        return values;
    }

    @Override
    public String toString() {
        return token.getType() + " " + token.getOrigin();
    }
}
