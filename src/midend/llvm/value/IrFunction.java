package midend.llvm.value;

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
}