package midend.llvm.instr.io;

import midend.llvm.type.IrBaseType;

public class GetCharInstr extends IoInstr {

    public GetCharInstr(String irName) {
        super(IrBaseType.INT8, irName);
    }

    public static String getDeclare() {
        return "declare i8 @get_char()";
    }

    @Override
    public String toString() {
        //eg: %v1 = call i8 @get_char()
        return irName + " = call i8 @get_char()";
    }
}