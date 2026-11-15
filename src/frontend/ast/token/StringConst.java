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

    public void parse() {
        token = getPresentToken();
        readToken();
    }

    public String toString() {
        return token.getType() + " " + token.getOrigin();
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

    public ArrayList<DataType> getFormatTypes() {
        ArrayList<DataType> types = new ArrayList<>();
        String text = getTokenString();

        for (int i = 0; i < text.length() - 1; i++) {
            if (text.charAt(i) == '%') {
                char next = text.charAt(i + 1);

                if (next == 'd') {
                    types.add(DataType.INT);
                    i++;
                } else if (next == 'c') {
                    types.add(DataType.CHAR);
                    i++;
                } else if (next == 's') {
                    types.add(DataType.CHAR_ARRAY);
                    i++;
                }
            }
        }

        return types;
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
}
