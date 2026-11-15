import error.CompileError;
import error.ErrorHandler;
import frontend.ast.CompUnit;
import frontend.lexer.Lexer;
import frontend.lexer.Token;
import frontend.parser.Parser;
import midend.symbol.SymbolManager;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;

public class Compiler {
    public static void main(String[] args) throws IOException {
        String source = Files.readString(Path.of("testfile.txt"));

        ErrorHandler errorHandler = new ErrorHandler();
        Lexer lexer = new Lexer(source, errorHandler);
        ArrayList<Token> tokens = new ArrayList<>();

        while (lexer.peekToken() != null) {
            tokens.add(lexer.peekToken());
            lexer.nextToken();
        }

        Parser parser = new Parser(tokens, errorHandler);
        CompUnit result = parser.parse();

        SymbolManager.init(errorHandler);
        result.visit();

        Files.deleteIfExists(Path.of("parser.txt"));

        if (errorHandler.isEmpty()) {
            Files.deleteIfExists(Path.of("error.txt"));

            Files.writeString(
                    Path.of("symbol.txt"),
                    SymbolManager.getRootTable().toString()
            );
        } else {
            Files.deleteIfExists(Path.of("symbol.txt"));

            errorHandler.getCompileErrors().sort(
                    Comparator.comparingInt(CompileError::getLine)
            );

            try (BufferedWriter writer =
                         Files.newBufferedWriter(Path.of("error.txt"))) {
                for (CompileError error :
                        errorHandler.getCompileErrors()) {
                    writer.write(error.toString());
                    writer.newLine();
                }
            }
        }

    }
}