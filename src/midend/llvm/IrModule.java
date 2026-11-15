package midend.llvm;

import midend.llvm.constant.IrConstantString;
import midend.llvm.instr.io.GetCharInstr;
import midend.llvm.instr.io.GetIntInstr;
import midend.llvm.instr.io.GetStringInstr;
import midend.llvm.instr.io.PrintCharInstr;
import midend.llvm.instr.io.PrintIntInstr;
import midend.llvm.instr.io.PrintStringInstr;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;

import java.util.ArrayList;

public class IrModule {
    private final ArrayList<String> declares;
    private final ArrayList<IrConstantString> stringConstants;
    private final ArrayList<IrGlobalValue> globalValues;
    private final ArrayList<IrFunction> functions;

    public IrModule() {
        this.declares = new ArrayList<>();
        this.stringConstants = new ArrayList<>();
        this.globalValues = new ArrayList<>();
        this.functions = new ArrayList<>();

        //申明所有的库函数
        declares.add(GetIntInstr.getDeclare());
        declares.add(GetCharInstr.getDeclare());
        declares.add(GetStringInstr.getDeclare());
        declares.add(PrintIntInstr.getDeclare());
        declares.add(PrintCharInstr.getDeclare());
        declares.add(PrintStringInstr.getDeclare());
    }

    /*
    Part1:添加对象
     */
    public void addStringConstant(IrConstantString stringConstant) {
        //用于printf的字符串常量
        stringConstants.add(stringConstant);
    }

    public void addGlobalValue(IrGlobalValue globalValue) {
        //全局申明
        globalValues.add(globalValue);
    }

    public void addFunction(IrFunction function) {
        //函数
        functions.add(function);
    }

    /*
    Part2:获取对象
     */
    public ArrayList<IrConstantString> getStringConstants() {
        return stringConstants;
    }

    public ArrayList<IrGlobalValue> getGlobalValues() {
        return globalValues;
    }

    public ArrayList<IrFunction> getFunctions() {
        return functions;
    }

    /*
    Part3:输出LLVM IR
     */
    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();

        // 库函数声明
        for (String declare : declares) {
            builder.append(declare).append("\n");
        }
        builder.append("\n");

        // 字符串常量
        for (IrConstantString stringConstant : stringConstants) {
            builder.append(stringConstant).append("\n");
        }
        builder.append("\n");

        // 全局变量、数组
        for (IrGlobalValue globalValue : globalValues) {
            builder.append(globalValue).append("\n");
        }
        builder.append("\n");

        // 函数定义
        for (IrFunction function : functions) {
            builder.append(function).append("\n");
        }

        return builder.toString();
    }
}