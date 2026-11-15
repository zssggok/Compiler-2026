package frontend.lexer;

public class Token {
    private final TokenType type;
    private final String origin;
    private final int line;
    private final Integer value;

    public Token(TokenType type, String origin, int line) {
        this.type = type;
        this.origin = origin;
        this.line = line;
        this.value = parseValue();
    }

    public TokenType getType() {
        return type;
    }

    public String getOrigin() {
        return origin;
    }

    public int getLine() {
        return line;
    }

    public Integer getValue() {
        return value;
    }

    @Override
    public String toString() {
        return type.name() + " " + origin;
    }

    private Integer parseValue() {
        if (type == TokenType.INTCON) {
            return Integer.parseInt(origin);
        } else if (type == TokenType.CHARCON) {
            char c1 = origin.charAt(1);
            if (c1 == '\\') {
                char c2 = origin.charAt(2);
                if (c2 == 'n') {
                    return 10;
                } else if (c2 == 't') {
                    return 9;
                } else if (c2 == 'r') {
                    return 13;
                } else if (c2 == '\\') {
                    return 92;
                } else if (c2 == '\'') {
                    return 39;
                } else if (c2 == '0') {
                    return 0;
                }
            } else {
                return (int) c1;
            }
        }
        return null;
    }

}
