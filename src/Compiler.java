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
        // 解析可选优化开关参数（无参数时默认开启全部优化，完全兼容评测机）
        OptimizeConfig.parseArgs(args);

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

            // 构建原始 LLVM IR
            IrBuilder.init();
            Visitor visitor = new Visitor(result);
            visitor.visit();
            IrModule irModule = IrBuilder.getCurrentModule();

            // 可选导出优化前中间代码（用于作业对比与提交）
            if (OptimizeConfig.DUMP_IR_BEFORE_OPT) {
                Files.writeString(Path.of("ir_before_opt.txt"), irModule.toString());
            }

            MipsModule mipsModule;
            if (OptimizeConfig.ENABLE_OPTIMIZATION) {
                // 运行中端优化（SSA、标量优化、循环专项优化）
                Map<IrFunction, Set<IrValue>> nonNegMap = Optimizer.optimizeIr(irModule);

                // 可选导出优化后中间代码（此时保留完整 SSA 形式，最便于阅读学习）
                if (OptimizeConfig.DUMP_IR_AFTER_OPT) {
                    Files.writeString(Path.of("ir_after_opt.txt"), irModule.toString());
                }

                // 退出 SSA 并生成优化后的 MIPS（图着色寄存器分配 + 乘除优化 + 窥孔优化）
                mipsModule = Optimizer.generateOptimizedMips(irModule, nonNegMap);
            } else {
                // 优化关闭：运行原始全栈式 MIPS 生成（用于生成“优化前”对比基线）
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