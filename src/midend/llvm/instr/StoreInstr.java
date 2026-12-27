package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsLsu;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

public class StoreInstr extends Instr {

    public StoreInstr(IrValue value, IrValue pointer) {
        super(IrBaseType.VOID, null);
        this.addUseValue(value);
        this.addUseValue(pointer);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        IrValue value = getValue();
        IrValue pointer = getPointer();
        //eg: store i32 10, i32* %v0
        return "store " + value.getIrType() + " " + value.getIrName() + ", " + pointer.getIrType() + " " + pointer.getIrName();
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        // 取得准备写入的值
        loadValueToRegister(getValue(), Register.T0);

        // 取得目标地址
        loadValueToRegister(getPointer(), Register.T1);

        // 根据目标对象类型，选择写入宽度
        IrType targetType = ((IrPointerType) getPointer().getIrType()).getTargetType();

        MipsLsu.LsuType storeType;

        if (targetType == IrBaseType.INT8 || targetType == IrBaseType.INT1) {
            storeType = MipsLsu.LsuType.SB;

        } else if (targetType == IrBaseType.INT32 || targetType instanceof IrPointerType) {
            storeType = MipsLsu.LsuType.SW;

        } else {
            throw new IllegalArgumentException("不支持的 store 类型：" + targetType);
        }

        // 写入目标地址
        new MipsLsu(storeType, Register.T0, Register.T1, 0);
    }

    /*
    Part3:基础读取接口
     */
    public IrValue getValue() {
        return useValueList.get(0);
    }

    public IrValue getPointer() {
        return useValueList.get(1);
    }
}