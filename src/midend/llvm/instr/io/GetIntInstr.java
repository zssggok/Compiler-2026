package midend.llvm.instr.io;

import backend.mips.Register;
import backend.mips.assembly.MipsSyscall;
import backend.mips.assembly.fake.MarsLi;
import midend.llvm.type.IrBaseType;

public class GetIntInstr extends IoInstr {

    public GetIntInstr(String irName) {
        super(IrBaseType.INT32, irName);
    }

    /*
    Part1:生成LLVM
     */
    public static String getDeclare() {
        return "declare i32 @get_int()";
    }

    @Override
    public String toString() {
        //eg: %v0 = call i32 @get_int()
        return irName + " = call i32 @get_int()";
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        new MarsLi(Register.V0, 5);
        new MipsSyscall();

        saveRegisterResult(this, Register.V0);
    }
}