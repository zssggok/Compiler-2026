package midend.visit;

import frontend.ast.func.FuncDef;
import frontend.ast.func.MainFuncDef;
import midend.llvm.IrBuilder;
import midend.llvm.instr.AllocateInstr;
import midend.llvm.instr.ReturnInstr;
import midend.llvm.instr.StoreInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrParameter;
import midend.llvm.value.IrValue;
import midend.symbol.FuncSymbol;
import midend.symbol.ValueSymbol;

public class VisitorFuncDef {
    /*
    Part1:普通函数定义
     */
    public static void visitFuncDef(FuncDef funcDef) {
        FuncSymbol symbol = funcDef.getSymbol();

        IrType returnType = getReturnType(symbol);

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
        if (returnType == IrBaseType.VOID && !VisitorBlock.isCurrentBlockTerminated()) {
            IrBuilder.addInstr(new ReturnInstr(null));
        }
    }

    private static void visitFormalParam(ValueSymbol symbol) {
        IrType baseType = symbol.isChar() ? IrBaseType.INT8 : IrBaseType.INT32;
        IrType parameterType = symbol.isArray() ? new IrPointerType(baseType) : baseType;

        IrParameter parameter = IrBuilder.createParameter(parameterType);

        if (symbol.isArray()) {
            // 数组形参直接保存首元素指针
            symbol.setIrValue(parameter);
        } else {
            // 标量按值传递，复制到局部存储中
            IrValue address = createLocalStorage(symbol, baseType);
            storeValue(parameter, address);
        }

    }

    private static IrType getReturnType(FuncSymbol symbol) {
        return switch (symbol.getSymbolType()) {
            case INT_FUNC -> IrBaseType.INT32;
            case CHAR_FUNC -> IrBaseType.INT8;
            case VOID_FUNC -> IrBaseType.VOID;

            default -> throw new IllegalStateException("非法的函数返回类型");
        };
    }

    /*
    Part2:主函数定义
     */
    public static void visitMainFuncDef(MainFuncDef mainFuncDef) {
        IrBuilder.createFunction("main", IrBaseType.INT32);
        VisitorBlock.visitBlock(mainFuncDef.getBlock());
    }

    /*
    Part3:指令生成方法
     */
    private static IrValue createLocalStorage(ValueSymbol symbol, IrType type) {
        //local声明指令：声明一个local量
        AllocateInstr address = new AllocateInstr(IrBuilder.getLocalVarName(), type);

        IrBuilder.addInstr(address);
        symbol.setIrValue(address);

        return address;
    }

    private static void storeValue(IrValue value, IrValue address) {
        //store指令：给目标address一个值
        StoreInstr store = new StoreInstr(value, address);
        IrBuilder.addInstr(store);
    }

}