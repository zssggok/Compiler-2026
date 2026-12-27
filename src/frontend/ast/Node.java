package frontend.ast;

import error.ErrorHandler;
import frontend.lexer.Token;
import frontend.lexer.TokenStream;
import frontend.lexer.TokenType;

import java.util.ArrayList;

public abstract class Node {
    private static TokenStream tokenStream;
    private static ErrorHandler errorHandler;

    public static void setTokenStream(TokenStream tokenStream) {
        Node.tokenStream = tokenStream;
    }
    public static void setErrorHandler(ErrorHandler errorHandler) {
        Node.errorHandler = errorHandler;
    }

    protected final SyntaxType syntaxType;
    protected final ArrayList<Node> components;
    protected boolean isPrint;

    //初始化
    public Node(SyntaxType syntaxType) {
        this.syntaxType = syntaxType;
        this.components = new ArrayList<>();
        this.isPrint = true;
    }

    /*
    Part1:语法分析
     */
    public abstract void parse();

    //添加子节点
    protected void addNode(Node childNode) {
        childNode.parse();
        this.components.add(childNode);
    }

    //用于Token读取
    protected Token peek(int step) {
        return tokenStream.peek(step);
    }

    protected TokenType getPresentTokenType() {
        return peek(0).getType();
    }

    public int getLine() {
        return components.get(0).getLine();
    }

    protected void readToken() {
        tokenStream.read();
    }

    //用于错误记录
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

    //用于回溯法
    protected void setBackPoint() {
        tokenStream.setBackPoint();
    }

    protected void goBackPoint() {
        tokenStream.goBackPoint();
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

    /*
    Part2:语义分析
     */
    public void visit() {
        for (Node component : components) {
            component.visit();
        }
    }

    //读取所有子节点
    public ArrayList<Node> getComponents() {
        return new ArrayList<>(components);
    }

    //错误记录
    protected void addSemanticError(int line, char kind) {
        //语义错误
        errorHandler.addError(line, kind);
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
