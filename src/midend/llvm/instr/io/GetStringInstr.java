package midend.llvm.instr.io;

import backend.mips.Register;
import backend.mips.assembly.MipsSyscall;
import backend.mips.assembly.fake.MarsLi;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

public class GetStringInstr extends IoInstr {

    public GetStringInstr(IrValue buffer, IrValue maxLen) {
        super(IrBaseType.VOID, null);

        this.addUseValue(buffer);
        this.addUseValue(maxLen);
    }

    /*
    Part1:生成LLVM
     */
    public static String getDeclare() {
        return "declare void @get_string(i8*, i32)";
    }

    @Override
    public String toString() {
        //eg: call void @get_string(i8* %buffer, i32 20)
        return "call void @get_string(i8* " + getBuffer().getIrName() + ", i32 " + getMaxLen().getIrName() + ")";
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        loadValueToRegister(getBuffer(), Register.A0);
        loadValueToRegister(getMaxLen(), Register.A1);
        new MarsLi(Register.V0, 8);
        new MipsSyscall();
    }

    /*
    Part3:基础读取接口
     */
    public IrValue getBuffer() {
        return useValueList.get(0);
    }

    public IrValue getMaxLen() {
        return useValueList.get(1);
    }

}