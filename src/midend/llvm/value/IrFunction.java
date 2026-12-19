package midend.llvm.value;

import backend.mips.MipsBuilder;
import backend.mips.assembly.MipsLabel;
import midend.llvm.type.IrFunctionType;
import midend.llvm.type.IrType;

import java.util.ArrayList;
import java.util.StringJoiner;

public class IrFunction extends IrValue {
    private final ArrayList<IrParameter> parameterList;
    private final ArrayList<IrBasicBlock> basicBlockList;

    public IrFunction(String irName, IrType returnType) {
        super(new IrFunctionType(returnType), irName);

        this.parameterList = new ArrayList<>();
        this.basicBlockList = new ArrayList<>();
    }

    /*
    Part1:形参管理
     */
    public void addParameter(IrParameter parameter) {
        parameterList.add(parameter);
    }

    public ArrayList<IrParameter> getParameterList() {
        return parameterList;
    }

    /*
    Part2:代码块管理
     */
    public void addBasicBlock(IrBasicBlock basicBlock) {
        basicBlockList.add(basicBlock);
    }

    public void addBasicBlockBefore(IrBasicBlock target, IrBasicBlock newBlock) {
        int idx = basicBlockList.indexOf(target);
        if (idx >= 0) {
            basicBlockList.add(idx, newBlock);
        } else {
            basicBlockList.add(newBlock);
        }
    }

    public void addBasicBlockAfter(IrBasicBlock target, IrBasicBlock newBlock) {
        int idx = basicBlockList.indexOf(target);
        if (idx >= 0) {
            basicBlockList.add(idx + 1, newBlock);
        } else {
            basicBlockList.add(newBlock);
        }
    }

    public void removeBasicBlock(IrBasicBlock basicBlock) {
        if (basicBlockList.remove(basicBlock)) {
            for (midend.llvm.instr.Instr instr : new ArrayList<>(basicBlock.getInstrList())) {
                basicBlock.removeInstr(instr);
            }
        }
    }

    public ArrayList<IrBasicBlock> getBasicBlocks() {
        return basicBlockList;
    }

    /*
    Part3:函数类型判断
     */
    public boolean isMainFunction() {
        return "@main".equals(irName);
    }

    public IrType getReturnType() {
        return ((IrFunctionType) irType).getReturnType();
    }

    /*
    Part4:输出LLVM
     */
    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();

        builder.append("define dso_local ")
                .append(getReturnType())
                .append(" ")
                .append(irName)
                .append("(");

        StringJoiner params = new StringJoiner(", ");

        for (IrParameter parameter : parameterList) {
            params.add(parameter.toString());
        }

        builder.append(params).append(") {\n");

        for (IrBasicBlock basicBlock : basicBlockList) {
            builder.append(basicBlock);
        }

        builder.append("}\n");
        return builder.toString();
    }

    /*
    Part5:转换为Mips
     */
    @Override
    public void toMips() {
        new MipsLabel(getMipsLabel());

        MipsBuilder.enterFunction();

        //参数由调用方提前写好，这里只作声明，不赋值
        for (IrParameter parameter : parameterList) {
            MipsBuilder.allocateStackForValue(parameter);
        }

        for (IrBasicBlock basicBlock : basicBlockList) {
            basicBlock.toMips();
        }
    }
}