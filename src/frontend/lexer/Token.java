package frontend.lexer;

public class Token {
    private final TokenType type;
    private final String origin;
    private final int line;

    public Token(TokenType type, String origin, int line) {
        this.type = type;
        this.origin = origin;
        this.line = line;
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

    @Override
    public String toString() {
        return type.name() + " " + origin;
    }

}
