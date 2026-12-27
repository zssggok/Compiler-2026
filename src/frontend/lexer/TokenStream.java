package frontend.lexer;

import java.util.ArrayList;
import java.util.Stack;

public class TokenStream {
    private ArrayList<Token> tokenList;
    private int presentPoint;
    private final Stack<Integer> backPoint;

    public TokenStream(ArrayList<Token> tokenList) {
        this.tokenList = tokenList;
        presentPoint = 0;
        backPoint = new Stack<>();
    }

    public void read() {
        //移动游标
        if (this.presentPoint >= this.tokenList.size()) {
            return;
        }
        this.presentPoint++;
    }

    public Token peek(int peekStep) {
        //读取Token
        if (this.presentPoint + peekStep >= this.tokenList.size()) {
            return new Token(TokenType.EOF, "end of token stream", -1);
        }
        return this.tokenList.get(this.presentPoint + peekStep);
    }

    public void setBackPoint() {
        //保存当前位置
        this.backPoint.push(this.presentPoint);
    }

    public void goBackPoint() {
        //恢复到最近保存的位置
        this.presentPoint = this.backPoint.pop();
    }
}
