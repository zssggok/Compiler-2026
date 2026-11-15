package frontend.lexer;

public enum TokenType {
    //标识符和常量(4个)
    IDENFR,
    INTCON,
    CHARCON,
    STRCON,

    //关键字(16个)
    CONSTTK,
    INTTK,
    CHARTK,
    VOIDTK,
    MAINTK,
    IFTK,
    ELSETK,
    WHILETK,
    SWITCHTK,
    CASETK,
    DEFAULTTK,
    BREAKTK,
    CONTINUETK,
    RETURNTK,
    STATICTK,
    PRINTFTK,

    //运算符(15个)
    PLUS,
    MINU,
    MULT,
    DIV,
    MOD,
    NOT,
    AND,
    OR,
    LSS,
    LEQ,
    GRE,
    GEQ,
    EQL,
    NEQ,
    ASSIGN,

    //界符(9个)
    SEMICN,
    COMMA,
    COLON,
    LPARENT,
    RPARENT,
    LBRACK,
    RBRACK,
    LBRACE,
    RBRACE,

    //错误
    EOF
}