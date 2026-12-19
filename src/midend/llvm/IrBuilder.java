package midend.llvm;

import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantString;
import midend.llvm.instr.Instr;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrLoop;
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

    //优化阶段使用的独立命名计数器（避免与前端生成的名称冲突）
    private static int optTempCount;
    private static int optBlockCount;

    //用于break和continue判断的栈
    private static final ArrayDeque<IrBasicBlock> breakTargets = new ArrayDeque<>();
    private static final ArrayDeque<IrBasicBlock> continueTargets = new ArrayDeque<>();

    /*
    Part1：初始化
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

    /**
     * 为优化 Pass 生成全局唯一的虚拟寄存器名。
     */
    public static String nextOptVarName() {
        return "%ov" + optTempCount++;
    }

    /**
     * 为优化 Pass 生成全局唯一的基本块名。
     */
    public static String nextOptBlockName(String prefix) {
        return prefix + "_" + optBlockCount++;
    }

    /*
    Part2: 获取当前位置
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

    public static void setCurrentBasicBlock(IrBasicBlock basicBlock) {
        currentBasicBlock = basicBlock;
    }

    /*
    Part3：局部量命名
     */
    public static String getLocalVarName() {
        return "%v" + localVarCount++;
    }

    /*
    Part4：创建函数、形参和基本块
     */
    public static IrFunction createFunction(String sourceName, IrType returnType) {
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
        IrBasicBlock basicBlock = new IrBasicBlock("b" + basicBlockCount++, currentFunction);

        currentFunction.addBasicBlock(basicBlock);
        return basicBlock;
    }

    public static IrParameter createParameter(IrType irType) {
        IrParameter parameter = new IrParameter(irType, "%p" + parameterCount++);

        currentFunction.addParameter(parameter);
        return parameter;
    }

    /*
    Part5：创建全局对象和字符串
     */
    public static IrGlobalValue createGlobalValue(IrConstant initialValue) {
        IrGlobalValue globalValue = new IrGlobalValue("@g" + globalVarCount++, initialValue);

        currentModule.addGlobalValue(globalValue);
        return globalValue;
    }

    public static IrConstantString createStringConstant(String stringValue) {
        IrConstantString stringConstant = new IrConstantString("@s" + stringConstantCount++, stringValue);

        currentModule.addStringConstant(stringConstant);
        return stringConstant;
    }

    /*
    Part6：添加指令
     */
    public static void addInstr(Instr instr) {
        currentBasicBlock.addInstr(instr);
    }

    /*
    Part7：while 的跳转目标
     */
    public static void enterLoop(IrLoop loop) {
        breakTargets.push(loop.getFollowBlock());
        continueTargets.push(loop.getCondBlock());
    }

    public static void leaveLoop() {
        breakTargets.pop();
        continueTargets.pop();
    }

    /*
    Part8：switch 的跳转目标
     */
    public static void enterSwitch(IrBasicBlock followBlock) {
        breakTargets.push(followBlock);
    }

    public static void leaveSwitch() {
        breakTargets.pop();
    }

    public static IrBasicBlock getBreakTarget() {
        return breakTargets.peek();
    }

    public static IrBasicBlock getContinueTarget() {
        return continueTargets.peek();
    }
}