package midend.llvm;

import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.constant.IrConstantString;
import midend.llvm.instr.*;
import midend.llvm.instr.AluInstr.AluType;
import midend.llvm.instr.CompareInstr.CompareOp;
import midend.llvm.instr.io.*;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrParameter;
import midend.llvm.value.IrValue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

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

    /*
    Part9:LLVM生成快捷方法
    */

    /**
     * @param type 存储对象的 LLVM 类型，例如 i32 或 i8*
     * @return 新局部变量的存储地址。例如对象类型为 i32 时返回 i32*
     */
    public static IrValue local(IrType type) {
        return emit(new AllocateInstr(getLocalVarName(), type));
    }

    /**
     * @param type 存储对象的 LLVM 类型
     * @param initialValue 写入的初值，类型应与 type 一致。指针变量的初值是要存进去的地址
     * @return 新局部变量的存储地址
     */
    public static IrValue local(IrType type, IrValue initialValue) {
        IrValue address = local(type);
        store(address, initialValue);
        return address;
    }

    /**
     * @param address 被读取对象的存储地址。对应表达式中的标量或数组元素
     * @return 这次读出的 SSA 值。若对象存放的是指针，读出的值就是一个地址
     */
    public static IrValue load(IrValue address) {
        return emit(new LoadInstr(getLocalVarName(), address));
    }

    /**
     * 将 value 写到 address 指向的存储位置。无返回值。
     * @param address 赋值目标的存储地址
     * @param value 要写入的值，类型应与目标对象一致。目标是指针变量时传入要保存的地址
     */
    public static void store(IrValue address, IrValue value) {
        emit(new StoreInstr(value, address));
    }

    /**
     * @param address 数组对象地址或首元素指针
     * @param index 整数下标值，可以是常量或已有指令的结果
     * @return 指定元素的地址。读取元素时交给 load，写入元素时交给 store
     */
    public static IrValue elementAddress(IrValue address, IrValue index) {
        return emit(new GepInstr(getLocalVarName(), address, index));
    }

    /**
     * @param address 数组对象地址或首元素指针
     * @param index Java int，生成 IR 时作为常量下标
     * @return 指定元素的地址
     */
    public static IrValue elementAddress(IrValue address, int index) {
        return elementAddress(address, new IrConstantInt(index));
    }

    /**
     * @param value 已经求出的操作数。转换类型时使用整数值，同类型输入直接复用
     * @param targetType 目标 LLVM 类型
     * @return 转换后的值。同类型时返回原对象
     */
    public static IrValue cast(IrValue value, IrType targetType) {
        IrType sourceType = value.getIrType();
        if (sourceType == targetType) {
            return value;
        }
        if ((sourceType == IrBaseType.INT8 || sourceType == IrBaseType.INT1) && targetType == IrBaseType.INT32) {
            return emit(new ExtendInstr(getLocalVarName(), value, targetType));
        }
        if (sourceType == IrBaseType.INT32 && targetType == IrBaseType.INT8) {
            return emit(new TruncInstr(getLocalVarName(), value, targetType));
        }
        throw new IllegalStateException("不支持的类型转换：" + sourceType + " → " + targetType);
    }

    /**
     * @param operator 算术或位运算类型
     * @param left 左操作数的整数值
     * @param right 右操作数的整数值
     * @return 运算结果的 SSA 值，类型与左操作数一致
     */
    public static IrValue binary(AluType operator, IrValue left, IrValue right) {
        IrType resultType = left.getIrType();
        IrValue left32 = cast(left, IrBaseType.INT32);
        IrValue right32 = cast(right, IrBaseType.INT32);
        return cast(emit(new AluInstr(getLocalVarName(), operator, left32, right32)), resultType);
    }

    /**
     * @param operator 比较类型
     * @param left 左操作数的整数值
     * @param right 右操作数的整数值
     * @return i1 布尔值
     */
    public static IrValue compare(CompareOp operator, IrValue left, IrValue right) {
        IrValue left32 = cast(left, IrBaseType.INT32);
        IrValue right32 = cast(right, IrBaseType.INT32);
        return emit(new CompareInstr(getLocalVarName(), operator, left32, right32));
    }

    /**
     * @param function 被调用的函数对象
     * @param arguments 已求值的实参，顺序与形参一致。标量形参传值，指针形参传地址
     * @return 调用指令。其结果类型与函数一致，void 调用无 SSA 结果
     */
    public static IrValue call(IrFunction function, List<IrValue> arguments) {
        String name = function.getReturnType() == IrBaseType.VOID ? null : getLocalVarName();
        return emit(new CallInstr(name, function, new ArrayList<>(arguments)));
    }

    /** 生成 get_int 调用。无参数，返回读取到的 i32 整数值。 */
    public static IrValue readInt() {
        return emit(new GetIntInstr(getLocalVarName()));
    }

    /** 生成 get_char 调用。无参数，返回读取到的 i8 字符值。 */
    public static IrValue readChar() {
        return emit(new GetCharInstr(getLocalVarName()));
    }

    /**
     * @param address 字符缓冲区的首字符地址，类型为 i8*
     * @param size i32 缓冲区长度值
     * @return void 调用指令。读入的内容写入缓冲区
     */
    public static IrValue readString(IrValue address, IrValue size) {
        return emit(new GetStringInstr(address, size));
    }

    /**
     * @param value 已求出的 i32 整数值。手里是变量地址时先调用 load
     * @return void 调用指令，无 SSA 结果
     */
    public static IrValue printInt(IrValue value) {
        return emit(new PrintIntInstr(value));
    }

    /**
     * @param value 已求出的 i8 字符值。手里是变量地址时先调用 load
     * @return void 调用指令，无 SSA 结果
     */
    public static IrValue printChar(IrValue value) {
        return emit(new PrintCharInstr(value));
    }

    /**
     * @param address 字符串首字符的 i8* 地址。手里是字符数组地址时先取第 0 个元素的地址
     * @return void 调用指令，无 SSA 结果
     */
    public static IrValue printString(IrValue address) {
        return emit(new PrintStringInstr(address));
    }

    /** 接收编译时已知的 Java 字符串。生成字符串常量后，把首字符地址交给 printString。无返回值。 */
    public static void printText(String text) {
        printString(elementAddress(createStringConstant(text), 0));
    }

    /** 接收已经求出的函数返回值。返回指针的函数传地址，void 函数传 null。本方法生成 ret，无 Java 返回值。 */
    public static void returnValue(IrValue value) {
        emit(new ReturnInstr(value));
    }

    //判断基本块是否结束
    /** 返回 Java boolean，表示当前块是否已经有终止指令。 */
    public static boolean isCurrentBlockTerminated() {
        return currentBasicBlock.getTerminator() != null;
    }

    //当前块未结束的时候补一条跳转
    /** 接收跳转目标基本块。当前块未结束时生成跳转，插入点保持原位。无返回值。 */
    public static void jumpIfOpen(IrBasicBlock target) {
        if (!isCurrentBlockTerminated()) {
            emit(new JumpInstr(target));
        }
    }

    /** 跳转到当前 break 目标。无参数，无返回值。 */
    public static void breakLoopOrSwitch() {
        emit(new JumpInstr(getBreakTarget()));
    }

    /** 跳转到当前 continue 目标。无参数，无返回值。 */
    public static void continueLoop() {
        emit(new JumpInstr(getContinueTarget()));
    }

    // 条件生成器在当前块生成跳转。回调在构造 IR 时执行。
    @FunctionalInterface
    public interface Condition {
        /** 接收条件为真和为假时的两个目标基本块，在当前块生成跳转。无返回值。 */
        void emit(IrBasicBlock whenTrue, IrBasicBlock whenFalse);
    }

    /**
     * @param expression 延迟执行的 IR 生成回调，返回条件的整数值或 i1 值
     * @return 条件生成器。调用它时根据条件值生成跳转
     */
    public static Condition condition(Supplier<IrValue> expression) {
        return (whenTrue, whenFalse) -> {
            IrValue value = expression.get();
            IrValue test = value.getIrType() == IrBaseType.INT1
                    ? value
                    : compare(CompareOp.NE, value, new IrConstantInt(0));
            emit(new BranchInstr(test, whenTrue, whenFalse));
        };
    }

    /**
     * @param left 左侧条件生成器
     * @param right 右侧条件生成器，生成的代码只在左侧为真时执行
     * @return 表示短路与的条件生成器
     */
    public static Condition and(Condition left, Condition right) {
        return (whenTrue, whenFalse) -> {
            IrBasicBlock rightBlock = createBasicBlock();
            left.emit(rightBlock, whenFalse);
            setCurrentBasicBlock(rightBlock);
            right.emit(whenTrue, whenFalse);
        };
    }

    /**
     * @param left 左侧条件生成器
     * @param right 右侧条件生成器，生成的代码只在左侧为假时执行
     * @return 表示短路或的条件生成器
     */
    public static Condition or(Condition left, Condition right) {
        return (whenTrue, whenFalse) -> {
            IrBasicBlock rightBlock = createBasicBlock();
            left.emit(whenTrue, rightBlock);
            setCurrentBasicBlock(rightBlock);
            right.emit(whenTrue, whenFalse);
        };
    }

    /**
     * 生成条件分支，最终将插入点设在汇合块。无返回值。
     * @param condition 条件生成器
     * @param thenBody 真分支的 IR 生成回调
     * @param elseBody 假分支的 IR 生成回调，省略时传 null
     */
    public static void ifElse(Condition condition, Runnable thenBody, Runnable elseBody) {
        IrBasicBlock thenBlock = createBasicBlock();
        IrBasicBlock exitBlock = createBasicBlock();
        IrBasicBlock elseBlock = elseBody == null ? exitBlock : createBasicBlock();
        condition.emit(thenBlock, elseBlock);

        setCurrentBasicBlock(thenBlock);
        thenBody.run();
        jumpIfOpen(exitBlock);

        if (elseBody != null) {
            setCurrentBasicBlock(elseBlock);
            elseBody.run();
            jumpIfOpen(exitBlock);
        }
        setCurrentBasicBlock(exitBlock);
    }

    /**
     * 生成 while 循环，最终将插入点设在退出块。无返回值。
     * @param condition 条件生成器
     * @param body 循环体的 IR 生成回调
     */
    public static void whileLoop(Condition condition, Runnable body) {
        emitLoop(condition, null, body);
    }

    /**
     * 生成 for 循环，最终将插入点设在退出块。无返回值。
     * @param init 初始化段的 IR 生成回调，省略时传 null
     * @param condition 条件生成器，传 null 表示恒真
     * @param update 更新段的 IR 生成回调，省略时传 null
     * @param body 循环体的 IR 生成回调
     */
    public static void forLoop(Runnable init, Condition condition, Runnable update, Runnable body) {
        if (init != null) {
            init.run();
        }
        emitLoop(condition, update, body);
    }

    /** 接收条件生成器、可选的更新回调和循环体回调。生成基本块和跳转后定位到退出块，无返回值。 */
    private static void emitLoop(Condition condition, Runnable update, Runnable body) {
        IrBasicBlock conditionBlock = createBasicBlock();
        IrBasicBlock bodyBlock = createBasicBlock();
        IrBasicBlock exitBlock = createBasicBlock();
        IrBasicBlock continueBlock = update == null ? conditionBlock : createBasicBlock();
        jumpIfOpen(conditionBlock);

        enterLoop(exitBlock, continueBlock);
        try {
            setCurrentBasicBlock(conditionBlock);
            if (condition == null) {
                jumpIfOpen(bodyBlock);
            } else {
                condition.emit(bodyBlock, exitBlock);
            }

            setCurrentBasicBlock(bodyBlock);
            body.run();
            jumpIfOpen(continueBlock);

            if (update != null) {
                setCurrentBasicBlock(continueBlock);
                update.run();
                jumpIfOpen(conditionBlock);
            }
        } finally {
            leaveLoop();
        }

        setCurrentBasicBlock(exitBlock);
    }

    // label 为 null 的分支是 default。分支体按源码顺序贯穿。
    public record SwitchCase(Integer label, Runnable body) {
    }

    /**
     * 生成 switch，最终将插入点设在退出块。无返回值。
     * @param value 已求出的整数选择值。手里是变量地址时先调用 load
     * @param cases 按源码顺序排列的分支描述
     */
    public static void switchOn(IrValue value, List<SwitchCase> cases) {
        IrValue selector = cast(value, IrBaseType.INT32);
        ArrayList<IrBasicBlock> bodyBlocks = new ArrayList<>();
        IrBasicBlock defaultBlock = null;
        for (SwitchCase branch : cases) {
            IrBasicBlock block = createBasicBlock();
            bodyBlocks.add(block);
            if (branch.label() == null) {
                defaultBlock = block;
            }
        }
        IrBasicBlock exitBlock = createBasicBlock();

        for (int i = 0; i < cases.size(); i++) {
            Integer label = cases.get(i).label();
            if (label != null) {
                IrValue match = compare(CompareOp.EQ, selector, new IrConstantInt(label));
                IrBasicBlock nextCheck = createBasicBlock();
                emit(new BranchInstr(match, bodyBlocks.get(i), nextCheck));
                setCurrentBasicBlock(nextCheck);
            }
        }
        jumpIfOpen(defaultBlock == null ? exitBlock : defaultBlock);

        enterSwitch(exitBlock);
        try {
            for (int i = 0; i < cases.size(); i++) {
                setCurrentBasicBlock(bodyBlocks.get(i));
                cases.get(i).body().run();
                IrBasicBlock nextBody = i + 1 < cases.size() ? bodyBlocks.get(i + 1) : exitBlock;
                jumpIfOpen(nextBody);
            }
        } finally {
            leaveSwitch();
        }
        setCurrentBasicBlock(exitBlock);
    }

    /** 接收指令对象，将它插入当前块，再返回同一个对象。 */
    private static <T extends Instr> T emit(T instruction) {
        addInstr(instruction);
        return instruction;
    }
}
