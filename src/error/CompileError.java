package error;

public class CompileError {
    private final int line;
    private final char kind;

    public CompileError(int line, char kind) {
        this.line = line;
        this.kind = kind;
    }

    public String toString() {
        return line + " " + kind;
    }

    public int getLine() {
        return this.line;
    }
}
