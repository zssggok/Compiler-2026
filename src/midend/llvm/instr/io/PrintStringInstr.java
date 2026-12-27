package midend.llvm.instr.io;

import backend.mips.Register;
import backend.mips.assembly.MipsSyscall;
import backend.mips.assembly.fake.MarsLi;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

public class PrintStringInstr extends IoInstr {
    public PrintStringInstr(IrValue printValue) {
        super(IrBaseType.VOID, null);
        this.addUseValue(printValue);
    }

    /*
    Part1:生成LLVM
     */
    public static String getDeclare() {
        return "declare void @put_string(i8*)";
    }

    @Override
    public String toString() {
        //eg: call void @put_string(i8* %str)
        return "call void @put_string(i8* " + getPrintValue().getIrName() + ")";
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        loadValueToRegister(getPrintValue(), Register.A0);

        new MarsLi(Register.V0, 4);
        new MipsSyscall();
    }

    /*
    Part3:基础读取接口
     */
    public IrValue getPrintValue() {
        return useValueList.get(0);
    }
}