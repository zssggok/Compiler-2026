package frontend.parser;

import frontend.lexer.TokenType;

public final class SyntaxCheck {
    private SyntaxCheck() {}

    public static boolean isExpStart(TokenType type) {
        return type.equals(TokenType.IDENFR) || type.equals(TokenType.INTCON) ||
                type.equals(TokenType.CHARCON) || type.equals(TokenType.PLUS) ||
                type.equals(TokenType.MINU) || type.equals(TokenType.LPARENT);
    }

    public static boolean isBTypeStart(TokenType type) {
        return type.equals(TokenType.INTTK) || type.equals(TokenType.CHARTK);
    }

    public static boolean isFuncDefStart(TokenType current, TokenType next) {
        return isFuncTypeStart(current) && next.equals(TokenType.IDENFR);
    }

    public static boolean isBlockDeclStart(TokenType type) {
        return type.equals(TokenType.CONSTTK) || type.equals(TokenType.STATICTK) || isBTypeStart(type);
    }

    public static boolean isGlobalDeclStart(TokenType current, TokenType next, TokenType nextNext) {
        return current.equals(TokenType.CONSTTK) ||
            ((isBTypeStart(current)) && !next.equals(TokenType.MAINTK) && !nextNext.equals(TokenType.LPARENT));
    }

    public static boolean isFuncCallStart(TokenType current, TokenType next) {
        return current.equals(TokenType.IDENFR) && next.equals(TokenType.LPARENT);
    }

    public static boolean isCastStart(TokenType current, TokenType next) {
        return current.equals(TokenType.LPARENT) && isBTypeStart(next);
    }

    // 运算符分类
    public static boolean isUnaryOp(TokenType type) {
        return type.equals(TokenType.PLUS) || type.equals(TokenType.MINU) || type.equals(TokenType.NOT);
    }

    /*
    Part2:辅助方法
     */
    public static boolean isFuncTypeStart(TokenType type) {
        //函数的类型
        return type.equals(TokenType.INTTK) || type.equals(TokenType.CHARTK) || type.equals(TokenType.VOIDTK);
    }
}