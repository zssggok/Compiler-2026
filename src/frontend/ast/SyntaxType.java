package frontend.ast;

public enum SyntaxType {
    // 编译单元，一切的开始
    COMP_UNIT("CompUnit"),

    //decl
    DECL("Decl"),
    CONST_DECL("ConstDecl"),
    VAR_DECL("VarDecl"),
    CONST_DEF("ConstDef"),
    VAR_DEF("VarDef"),

    //func
    FUNC_DEF("FuncDef"),
    FUNC_FORMAL_PARAM("FuncFParam"),
    FUNC_FORMAL_PARAM_S("FuncFParams"),
    FUNC_REAL_PARAM_S("FuncRParams"),
    MAIN_FUNC_DEF("MainFuncDef"),

    //Block
    BLOCK("Block"),
    BLOCK_ITEM("BlockItem"),

    //Stmt
    STMT("Stmt"),
    CASE_STMT("CaseStmt"),

    //Token
    BTYPE("BType"),
    CHAR_CONST("CharConst"),
    FUNC_TYPE("FuncType"),
    IDENT("Ident"),
    INT_CONST("IntConst"),
    STRING_CONST("StringConst"),
    TOKEN("Token"),

    //exp
    COND_EXP("Cond"),
    CONST_EXP("ConstExp"),
    EXP("Exp"),
    LVAL_EXP("LVal"),
    PRIMARY_EXP("PrimaryExp"),
    UNARY_EXP("UnaryExp"),
    UNARY_OP("UnaryOp"),
    MUL_EXP("MulExp"),
    ADD_EXP("AddExp"),
    REL_EXP("RelExp"),
    EQ_EXP("EqExp"),
    LAND_EXP("LAndExp"),
    LOR_EXP("LOrExp"),

    //value
    CONST_INIT_VAL("ConstInitVal"),
    INIT_VAL("InitVal"),
    NUMBER("Number");

    private final String typeName;

    SyntaxType(String typeName) {
        this.typeName = typeName;
    }

    @Override
    public String toString() {
        return this.typeName;
    }
}
