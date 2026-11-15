package midend.llvm.instr;

import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.StringJoiner;

public class CallInstr extends Instr {

    public CallInstr(String irName, IrFunction targetFunction, ArrayList<IrValue> paramList) {
        super(targetFunction.getReturnType(), targetFunction.getReturnType() == IrBaseType.VOID ? null : irName);
        this.addUseValue(targetFunction);

        for (IrValue param : paramList) {
            this.addUseValue(param);
        }
    }

    public IrFunction getTargetFunction() {
        return (IrFunction) useValueList.get(0);
    }

    public ArrayList<IrValue> getParamList() {
        return new ArrayList<>(useValueList.subList(1, useValueList.size()));
    }

    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();

        //eg: %v0 = call i32 @f_add(i32 10, i32 20)
        if (irType != IrBaseType.VOID) {
            builder.append(irName).append(" = ");
        }

        builder.append("call ")
                .append(irType)
                .append(" ")
                .append(getTargetFunction().getIrName())
                .append("(");

        StringJoiner params = new StringJoiner(", ");

        for (IrValue param : getParamList()) {
            params.add(param.getIrType() + " " + param.getIrName());
        }

        builder.append(params).append(")");
        return builder.toString();
    }
}