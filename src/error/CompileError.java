package error;

public class CompileError {
    //错误所在的行号
    private final int line;
    //错误码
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
