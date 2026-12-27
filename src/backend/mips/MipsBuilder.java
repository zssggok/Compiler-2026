package backend.mips;

import backend.mips.assembly.MipsAssembly;
import backend.mips.assembly.MipsType;
import midend.llvm.instr.AllocateInstr;
import midend.llvm.instr.Instr;
import midend.llvm.instr.MoveInstr;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.HashMap;

public class MipsBuilder {
    //当前正在生成的Mips程序
    private static MipsModule currentModule;
    private static int internalLabelCount;
    //当前函数被分配到的栈偏移
    private static int stackOffset;
    //IR值到栈偏移的映射
    private static HashMap<IrValue, Integer> stackOffsetMap;
    private static HashMap<AllocateInstr, Integer> objectOffsets;

    /*
    Part1:初始化方法
     */
    //初始化整个程序
    public static void init() {
        currentModule = new MipsModule();
        internalLabelCount = 0;
        stackOffset = 0;
        stackOffsetMap = new HashMap<>();
    }

    //初始化函数的栈
    public static void enterFunction(IrFunction function) {
        stackOffset = 0;
        stackOffsetMap = new HashMap<>();
        objectOffsets = new HashMap<>();
        function.getParameterList().forEach(MipsBuilder::allocateStackForValue);
        // Reserve the complete frame before calls or uses in earlier-emitted blocks.
        for (IrBasicBlock block : function.getBasicBlocks()) {
            for (Instr instr : block.getInstrList()) {
                if (instr instanceof AllocateInstr allocation) {
                    objectOffsets.put(allocation, allocateStackSpace(getTypeSize(allocation.getTargetType())));
                }
                if (instr instanceof MoveInstr move) {
                    allocateStackForValue(move.getDst());
                } else if (instr.getIrName() != null) {
                    allocateStackForValue(instr);
                }
            }
        }
    }

    public static int getObjectOffset(AllocateInstr allocation) {
        return objectOffsets.get(allocation);
    }

    /*
    Part2:加入新的汇编语句
     */
    public static void addAssembly(MipsAssembly assembly) {
        if (assembly.getMipsType() == MipsType.DATA) {
            currentModule.addToData(assembly);
        } else {
            currentModule.addToText(assembly);
        }
    }

    public static String nextInternalLabel() {
        return "__mips_internal_" + internalLabelCount++;
    }

    /*
    Part3:获取某个IrValue的栈槽位
     */
    public static int allocateStackForValue(IrValue value) {
        //为IR计算结果分配一个 4 字节栈槽
        Integer offset = stackOffsetMap.get(value);

        if (offset == null) {
            offset = allocateStackSpace(4);
            stackOffsetMap.put(value, offset);
        }

        return offset;
    }

    public static int allocateStackSpace(int byteSize) {
        // 分配实际对象空间，返回对象起始位置相对当前函数栈基准的偏移
        stackOffset = Math.floorDiv(stackOffset - byteSize, 4) * 4;
        return stackOffset;
    }

    /*
    Part4:读取方法
     */
    public static MipsModule getCurrentModule() {
        return currentModule;
    }

    public static int getCurrentStackOffset() {
        return stackOffset;
    }

    public static Integer getStackValueOffset(IrValue value) {
        return stackOffsetMap.get(value);
    }

    public static int getTypeSize(IrType type) {
        // 获取实际对象占用的字节数
        if (type == IrBaseType.INT32 || type instanceof IrPointerType) {
            return 4;
        }
        else if (type == IrBaseType.INT8 || type == IrBaseType.INT1) {
            return 1;
        }
        else if (type instanceof IrArrayType arrayType) {
            return arrayType.getArraySize() * getTypeSize(arrayType.getElementType());
        }
        else {
            throw new IllegalArgumentException("不能分配空间的类型：" + type);
        }
    }
}
