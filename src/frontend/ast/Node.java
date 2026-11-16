package frontend.ast;

import error.ErrorHandler;
import frontend.lexer.Token;
import frontend.lexer.TokenStream;
import frontend.lexer.TokenType;

import java.util.ArrayList;

public abstract class Node {
    protected final SyntaxType syntaxType;
    protected final ArrayList<Node> components;
    protected boolean isPrint;

    private static TokenStream tokenStream;
    private static ErrorHandler errorHandler;

    //初始化
    public Node(SyntaxType syntaxType) {
        this.syntaxType = syntaxType;
        this.components = new ArrayList<>();
        this.isPrint = true;
    }

    public static void setTokenStream(TokenStream tokenStream) {
        Node.tokenStream = tokenStream;
    }

    public static void setErrorHandler(ErrorHandler errorHandler) {
        Node.errorHandler = errorHandler;
    }

    //语法分析
    public abstract void parse();

    //语义分析
    public void visit() {
        for (Node component : components) {
            component.visit();
        }
    }

    //添加子节点
    protected void addNode(Node childNode) {
        childNode.parse();
        this.components.add(childNode);
    }

    //Token的读取方法
    protected Token peek(int step) {
        return tokenStream.peek(step);
    }

    protected Token getPresentToken() {
        return this.peek(0);
    }

    protected TokenType getPresentTokenType() {
        return getPresentToken().getType();
    }

    public int getLine() {
        return components.get(0).getLine();
    }

    protected int getPresentLine() {
        return getPresentToken().getLine();
    }

    protected void readToken() {
        tokenStream.read();
    }

    protected void setBackPoint() {
        tokenStream.setBackPoint();
    }

    protected void goBackPoint() {
        tokenStream.goBackPoint();
    }

    //Error处理方法
    protected void addMissSemicnError() {
        //i：缺少;
        errorHandler.addError(getBeforeLine(), 'i');
    }

    protected void addMissRParentError() {
        //j：缺少)
        errorHandler.addError(getBeforeLine(), 'j');
    }

    protected void addMissRBrackError() {
        //k：缺少]
        errorHandler.addError(getBeforeLine(), 'k');
    }

    protected void addSemanticError(int line, char kind) {
        //语义错误
        errorHandler.addError(line, kind);
    }

    protected void stopRecordError() {
        errorHandler.stopRecordError();
    }

    protected void resumeRecordError() {
        errorHandler.resumeRecordError();
    }

    protected int getBeforeLine() {
        return this.peek(-1).getLine();
    }

    protected boolean hasErrors() {
        return !errorHandler.isEmpty();
    }

    //给Visitor生成器提供的读取方法
    public ArrayList<Node> getComponents() {
        return new ArrayList<>(components);
    }

    //输出管理
    public String toString() {
        StringBuilder stringBuilder = new StringBuilder();
        for (Node node : this.components) {
            stringBuilder.append(node);
            stringBuilder.append("\n");
        }

        if (isPrint) {
            stringBuilder.append("<" + this.syntaxType + ">");
        } else {
            if (!stringBuilder.isEmpty() &&
                    stringBuilder.charAt(stringBuilder.length() - 1) == '\n') {
                stringBuilder.setLength(stringBuilder.length() - 1);
            }
        }
        return stringBuilder.toString();
    }

}
