package frontend.ast.value;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.CharConst;
import frontend.ast.token.IntConst;
import frontend.lexer.TokenType;
import midend.symbol.DataType;

public class Number extends Node {
    private DataType dataType = DataType.ERROR;

    public Number() {
        super(SyntaxType.NUMBER);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        if (getPresentTokenType().equals(TokenType.INTCON)) {
            this.addNode(new IntConst());
        }
        else {
            this.addNode(new CharConst());
        }
    }

    /*
    Part2:语义分析部分
    */
    @Override
    public void visit() {
        Node child = components.get(0);

        if (child instanceof IntConst) {
            dataType = DataType.INT;
        } else if (child instanceof CharConst) {
            dataType = DataType.CHAR;
        }
    }

    public DataType getDataType() {
        return dataType;
    }

    public int getValue() {
        Node child = components.get(0);

        if (child instanceof IntConst) {
            //int类型
            IntConst number = (IntConst) child;
            return Integer.parseInt(number.getTokenString());
        } else {
            //char类型
            CharConst character = (CharConst) child;
            String text = character.getTokenString();

            //普通字符
            if (text.charAt(1) != '\\') {
                return text.charAt(1);
            } else {
                //转义字符
                return switch (text.charAt(2)) {
                    case 'n' -> '\n';
                    case 't' -> '\t';
                    case 'r' -> '\r';
                    case '0' -> '\0';
                    case '\\' -> '\\';
                    case '\'' -> '\'';
                    default -> throw new IllegalStateException("未知字符转义：" + text);
                };
            }
        }
    }

    public Long getValueLong() {
        if (components.get(0) instanceof IntConst number) {
            return Long.parseLong(number.getTokenString());
        }
        return null;
    }

}
