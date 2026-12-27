package midend.llvm.constant;

import backend.mips.assembly.data.MipsByte;
import midend.llvm.type.IrBaseType;

public class IrConstantChar extends IrConstant {
    private final int value;

    public IrConstantChar(int value) {
        super(IrBaseType.INT8, String.valueOf(value & 0xFF));
        this.value = value & 0xFF;
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        return irType + " " + value;
    }

    /*
    Part2:生成data段的申明
     */
    @Override
    public void mipsDeclare(String label) {
        new MipsByte(label, value);
    }

    /*
    Part3:基础读取接口
     */
    public int getValue() {
        return value;
    }
}