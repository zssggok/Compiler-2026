import backend.mips.MipsBuilder;
import backend.mips.MipsModule;
import error.CompileError;
import error.ErrorHandler;
import frontend.ast.CompUnit;
import frontend.lexer.Lexer;
import frontend.lexer.Token;
import frontend.parser.Parser;
import midend.llvm.IrBuilder;
import midend.llvm.IrModule;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import midend.symbol.SymbolManager;
import midend.visit.Visitor;
import optimize.OptimizeConfig;
import optimize.Optimizer;
import optimize.backend.OptMipsGenerator;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;

public class Compiler {
    public static void main(String[] args) throws IOException {
        //优化开关
        boolean optimize = OptimizeConfig.ENABLE_OPTIMIZATION;
        boolean optimizedBackend = OptimizeConfig.ENABLE_OPTIMIZED_BACKEND;
        if (args.length > 0) {
            if (args.length != 1)
                throw new IllegalArgumentException("Expected one compilation mode");
            switch (args[0]) {
                case "--no-opt" -> optimize = false;
                case "--midend-only" -> {
                    optimize = true;
                    optimizedBackend = false;
                }
                case "--full-opt" -> {
                    optimize = true;
                    optimizedBackend = true;
                }
                default -> throw new IllegalArgumentException("Unknown compilation mode: " + args[0]);
            }
        }

        //指明读取文件
        String source = Files.readString(Path.of("testfile.txt"));

        //词法分析阶段
        ErrorHandler errorHandler = new ErrorHandler();
        Lexer lexer = new Lexer(source, errorHandler);
        ArrayList<Token> tokens = new ArrayList<>();
        while (lexer.peekToken() != null) {
            tokens.add(lexer.peekToken());
            lexer.nextToken();
        }

        //语法分析阶段
        Parser parser = new Parser(tokens, errorHandler);
        CompUnit result = parser.parse();
        SymbolManager.init(errorHandler);
        result.visit();

        if (errorHandler.isEmpty()) {
            Files.deleteIfExists(Path.of("error.txt"));

            // 构建原始 LLVM IR
            IrBuilder.init();
            Visitor visitor = new Visitor(result);
            visitor.visit();
            IrModule irModule = IrBuilder.getCurrentModule();

            //可选导出优化前中间代码
            if (OptimizeConfig.DUMP_IR_BEFORE_OPT) {
                Files.writeString(Path.of("ir_before_opt.txt"), irModule.toString());
            }

            Map<IrFunction, Set<IrValue>> nonNegMap = Map.of();
            if (optimize) {
                // 运行中端优化（SSA、标量优化、循环专项优化）
                nonNegMap = Optimizer.optimizeIr(irModule);

                // 可选导出优化后中间代码（此时保留完整 SSA 形式，最便于阅读学习）
                if (OptimizeConfig.DUMP_IR_AFTER_OPT) {
                    Files.writeString(Path.of("ir_after_opt.txt"), irModule.toString());
                }

                Optimizer.lowerOutOfSsa(irModule);
            }

            MipsModule mipsModule;
            if (optimize && optimizedBackend) {
                mipsModule = OptMipsGenerator.generate(irModule, nonNegMap);
            } else {
                // 普通后端
                MipsBuilder.init();
                irModule.toMips();
                mipsModule = MipsBuilder.getCurrentModule();
            }

            // 输出最终 MIPS 汇编
            Files.writeString(Path.of("mips.txt"), mipsModule.toString());
        }
        else {
            Files.deleteIfExists(Path.of("mips.txt"));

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
