package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsJump;
import backend.mips.assembly.MipsLsu;
import backend.mips.assembly.fake.MarsLi;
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

    /*
    Part1:生成LLVM
     */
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

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        // 有返回值时，先给调用结果预留栈槽
        if (irType != IrBaseType.VOID) {
            MipsBuilder.allocateStackForValue(this);
        }

        int currentOffset = MipsBuilder.getCurrentStackOffset();
        //保存当前函数的 SP 和 RA
        new MipsLsu(MipsLsu.LsuType.SW, Register.SP, Register.SP, currentOffset - 4);
        new MipsLsu(MipsLsu.LsuType.SW, Register.RA, Register.SP, currentOffset - 8);

        //被调用函数的栈基准，相对当前 SP 的偏移
        int calleeOffset = currentOffset - 8;
        //将实参写入被调用函数的参数槽
        ArrayList<IrValue> params = getParamList();
        for (int i = 0; i < params.size(); i++) {
            loadValueToRegister(params.get(i), Register.T0);

            int paramOffset = calleeOffset - 4 * (i + 1);
            new MipsLsu(MipsLsu.LsuType.SW, Register.T0, Register.SP, paramOffset);
        }

        //参数准备完毕后，切换到被调用函数的栈基准
        new MarsLi(Register.T0, calleeOffset);
        new MipsAlu(MipsAlu.AluType.ADDU, Register.SP, Register.SP, Register.T0);

        //调用函数，JAL 将返回位置写入 RA
        new MipsJump(MipsJump.JumpType.JAL, getTargetFunction().getMipsLabel());

        //函数返回后，SP 仍是被调用函数的栈基准
        new MipsLsu(MipsLsu.LsuType.LW, Register.RA, Register.SP, 0);
        new MipsLsu(MipsLsu.LsuType.LW, Register.SP, Register.SP, 4);

        //SP 已恢复，可以保存调用结果
        if (irType != IrBaseType.VOID) {
            saveRegisterResult(this, Register.V0);
        }
    }

    /*
    Part3:基础读取接口
     */
    public IrFunction getTargetFunction() {
        return (IrFunction) useValueList.get(0);
    }

    public ArrayList<IrValue> getParamList() {
        return new ArrayList<>(useValueList.subList(1, useValueList.size()));
    }

}