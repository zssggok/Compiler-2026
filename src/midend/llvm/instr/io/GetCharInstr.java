package midend.llvm.instr.io;

import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsSyscall;
import backend.mips.assembly.fake.MarsLi;
import midend.llvm.type.IrBaseType;

public class GetCharInstr extends IoInstr {

    public GetCharInstr(String irName) {
        super(IrBaseType.INT8, irName);
    }

    /*
    Part1:生成LLVM
     */
    public static String getDeclare() {
        return "declare i8 @get_char()";
    }

    @Override
    public String toString() {
        //eg: %v1 = call i8 @get_char()
        return irName + " = call i8 @get_char()";
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        new MarsLi(Register.V0, 12);
        new MipsSyscall();

        //保持 i8 值高位为零的存储约定
        new MipsAlu(MipsAlu.AluType.ANDI, Register.V0, Register.V0, 255);

        saveRegisterResult(this, Register.V0);
    }
}