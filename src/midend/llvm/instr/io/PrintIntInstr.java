package midend.llvm.instr.io;

import backend.mips.Register;
import backend.mips.assembly.MipsSyscall;
import backend.mips.assembly.fake.MarsLi;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

public class PrintIntInstr extends IoInstr {

    public PrintIntInstr(IrValue printValue) {
        super(IrBaseType.VOID, null);
        this.addUseValue(printValue);
    }

    /*
    Part1:生成LLVM
    */
    public static String getDeclare() {
        return "declare void @put_int(i32)";
    }

    @Override
    public String toString() {
        //eg: call void @put_int(i32 %v0)
        return "call void @put_int(i32 " + getPrintValue().getIrName() + ")";
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        loadValueToRegister(getPrintValue(), Register.A0);

        new MarsLi(Register.V0, 1);
        new MipsSyscall();
    }

    /*
    Part3:基础读取接口
     */
    public IrValue getPrintValue() {
        return useValueList.get(0);
    }
}