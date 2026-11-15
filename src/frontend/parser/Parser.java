package frontend.parser;

import error.ErrorHandler;
import frontend.ast.CompUnit;
import frontend.ast.Node;
import frontend.lexer.Token;
import frontend.lexer.TokenStream;

import java.util.ArrayList;

public class Parser {
    private final TokenStream tokenStream;
    private final ErrorHandler errorHandler;

    public Parser(ArrayList<Token> tokens, ErrorHandler errorHandler) {
        this.tokenStream = new TokenStream(tokens);
        this.errorHandler = errorHandler;
    }

    public CompUnit parse() {
        Node.setTokenStream(this.tokenStream);
        Node.setErrorHandler(this.errorHandler);

        CompUnit result = new CompUnit();
        result.parse();
        return result;
    }
}