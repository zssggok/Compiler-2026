package midend.visit;

import frontend.ast.func.FuncDef;
import frontend.ast.func.MainFuncDef;
import midend.llvm.IrBuilder;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrParameter;
import midend.symbol.FuncSymbol;
import midend.symbol.ValueSymbol;

public class VisitorFuncDef {
    /*
    Part1:普通函数定义
     */
    public static void visitFuncDef(FuncDef funcDef) {
        FuncSymbol symbol = funcDef.getSymbol();

        IrType returnType = IrTypeConverter.toIrScalar(symbol.getSymbolType().baseType());

        // 创建函数，同时建立入口基本块
        IrFunction function = IrBuilder.createFunction(symbol.getSymbolName(), returnType);

        // 必须在生成函数体前绑定，以支持函数调用自身
        symbol.setIrValue(function);

        // 创建形参并绑定其符号
        for (int i = 0; i < symbol.getParamCount(); i++) {
            visitFormalParam(symbol.getFormalParam(i));
        }

        // 生成函数体
        VisitorBlock.visitBlock(funcDef.getBlock());

        // void 函数允许没有显式 return
        if (returnType == IrBaseType.VOID && !IrBuilder.isCurrentBlockTerminated()) {
            IrBuilder.returnValue(null);
        }
    }

    private static void visitFormalParam(ValueSymbol symbol) {
        IrType baseType = IrTypeConverter.toIrScalar(symbol.getSymbolType().baseType());
        IrType parameterType = symbol.isArray() ? new IrPointerType(baseType) : baseType;

        IrParameter parameter = IrBuilder.createParameter(parameterType);

        if (symbol.isArray()) {
            // 数组形参直接保存首元素指针
            symbol.setIrValue(parameter);
        } else {
            // 标量按值传递，复制到局部存储中
            symbol.setIrValue(IrBuilder.local(baseType, parameter));
        }
    }

    /*
    Part2:主函数定义
     */
    public static void visitMainFuncDef(MainFuncDef mainFuncDef) {
        IrBuilder.createFunction("main", IrBaseType.INT32);
        VisitorBlock.visitBlock(mainFuncDef.getBlock());
    }
}
