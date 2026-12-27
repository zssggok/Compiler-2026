package frontend.ast.token;

import frontend.lexer.TokenType;
import midend.symbol.DataType;

public final class TypeKeyword {
    private TypeKeyword() {}

    static DataType toDataType(TokenType token) {
        return switch (token) {
            case INTTK -> DataType.INT;
            case CHARTK -> DataType.CHAR;
            case VOIDTK -> DataType.VOID;
            default -> throw new IllegalArgumentException("未知的类型: " + token);
        };
    }
}
