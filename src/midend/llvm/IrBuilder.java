package midend.llvm;

import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantString;
import midend.llvm.instr.Instr;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrParameter;

import java.util.ArrayDeque;

public class IrBuilder {
    //当前构造的程序
    private static IrModule currentModule;
    //当前的函数
    private static IrFunction currentFunction;
    //当前的代码块
    private static IrBasicBlock currentBasicBlock;

    //用于产生名称的计数器
    //全局量
    private static int globalVarCount;
    //字符串
    private static int stringConstantCount;
    //代码块
    private static int basicBlockCount;
    //局部量
    private static int localVarCount;
    //形参量
    private static int parameterCount;

    //用于break和continue判断的栈
    private static final ArrayDeque<IrBasicBlock> breakTargets = new ArrayDeque<>();
    private static final ArrayDeque<IrBasicBlock> continueTargets = new ArrayDeque<>();

    //优化阶段使用的独立命名计数器
    private static int optTempCount;
    private static int optBlockCount;

    /*
    Part1:初始化
     */
    public static void init() {
        currentModule = new IrModule();
        currentFunction = null;
        currentBasicBlock = null;

        globalVarCount = 0;
        stringConstantCount = 0;
        basicBlockCount = 0;
        localVarCount = 0;
        parameterCount = 0;
        optTempCount = 0;
        optBlockCount = 0;

        breakTargets.clear();
        continueTargets.clear();
    }

    /*
    Part2:获取当前位置
     */
    public static IrModule getCurrentModule() {
        return currentModule;
    }

    public static IrFunction getCurrentFunction() {
        return currentFunction;
    }

    public static IrBasicBlock getCurrentBasicBlock() {
        return currentBasicBlock;
    }

    /*
    Part3:命名
     */
    public static String getLocalVarName() {
        //局部变量命名
        return "%v" + localVarCount++;
    }

    //以下方法用于优化
    public static String nextOptVarName() {
        return "%ov" + optTempCount++;
    }

    public static String nextOptBlockName(String prefix) {
        return prefix + "_" + optBlockCount++;
    }

    /*
    Part4:新增
     */
    public static IrFunction createFunction(String sourceName, IrType returnType) {
        //创建新的函数
        String irName = "main".equals(sourceName) ? "@main" : "@f_" + sourceName;

        IrFunction function = new IrFunction(irName, returnType);
        currentModule.addFunction(function);

        currentFunction = function;

        localVarCount = 0;
        parameterCount = 0;

        breakTargets.clear();
        continueTargets.clear();

        //自动建立函数入口块，并切换到该块
        currentBasicBlock = createBasicBlock();

        return function;
    }

    public static IrBasicBlock createBasicBlock() {
        //创建新的基本块
        IrBasicBlock basicBlock = new IrBasicBlock("b" + basicBlockCount++);

        currentFunction.addBasicBlock(basicBlock);
        return basicBlock;
    }

    public static IrParameter createParameter(IrType irType) {
        //创建新的形参
        IrParameter parameter = new IrParameter(irType, "%p" + parameterCount++);

        currentFunction.addParameter(parameter);
        return parameter;
    }

    public static IrGlobalValue createGlobalValue(IrConstant initialValue) {
        //创建新的全局变量
        IrGlobalValue globalValue = new IrGlobalValue("@g" + globalVarCount++, initialValue);

        currentModule.addGlobalValue(globalValue);
        return globalValue;
    }

    public static IrConstantString createStringConstant(String stringValue) {
        //创建字符串常量
        IrConstantString stringConstant = new IrConstantString("@s" + stringConstantCount++, stringValue);

        currentModule.addStringConstant(stringConstant);
        return stringConstant;
    }

    public static void addInstr(Instr instr) {
        //加入新的指令
        currentBasicBlock.addInstr(instr);
    }

    /*
    Part5:切换基本块
     */
    public static void setCurrentBasicBlock(IrBasicBlock basicBlock) {
        currentBasicBlock = basicBlock;
    }

    /*
    Part6:循环的跳转目标
     */
    public static void enterLoop(IrBasicBlock breakTarget, IrBasicBlock continueTarget) {
        breakTargets.push(breakTarget);
        continueTargets.push(continueTarget);
    }

    public static void leaveLoop() {
        breakTargets.pop();
        continueTargets.pop();
    }

    /*
    Part7:switch 的跳转目标
     */
    public static void enterSwitch(IrBasicBlock followBlock) {
        breakTargets.push(followBlock);
    }

    public static void leaveSwitch() {
        breakTargets.pop();
    }

    /*
    Part8:获取跳转目标
     */
    public static IrBasicBlock getBreakTarget() {
        return breakTargets.peek();
    }

    public static IrBasicBlock getContinueTarget() {
        return continueTargets.peek();
    }
}
