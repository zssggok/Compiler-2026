package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsLsu;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.value.IrValue;

public class LoadInstr extends Instr {

    public LoadInstr(String irName, IrValue pointer) {
        super(((IrPointerType) pointer.getIrType()).getTargetType(), irName);
        this.addUseValue(pointer);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        IrValue pointer = getPointer();
        //eg: %v2 = load i32, i32* %v0
        return irName + " = load " + irType + ", " + pointer.getIrType() + " " + pointer.getIrName();
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        // 取得源对象地址
        loadValueToRegister(getPointer(), Register.T0);

        //根据读取结果的类型，选择读取宽度
        MipsLsu.LsuType loadType;
        if (irType == IrBaseType.INT8 || irType == IrBaseType.INT1) {
            loadType = MipsLsu.LsuType.LBU;

        } else if (irType == IrBaseType.INT32 || irType instanceof IrPointerType) {
            loadType = MipsLsu.LsuType.LW;

        } else {
            throw new IllegalArgumentException("不支持的 load 类型：" + irType);
        }

        //从对象地址读取内容
        new MipsLsu(loadType, Register.T1, Register.T0, 0);

        //保存本条 load 指令产生的结果
        saveRegisterResult(this, Register.T1);
    }

    /*
    Part3:基础读取接口
     */
    public IrValue getPointer() {
        return useValueList.get(0);
    }
}