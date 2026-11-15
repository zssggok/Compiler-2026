package midend.llvm.instr.io;

import midend.llvm.type.IrBaseType;

public class GetIntInstr extends IoInstr {

    public GetIntInstr(String irName) {
        super(IrBaseType.INT32, irName);
    }

    public static String getDeclare() {
        return "declare i32 @get_int()";
    }

    @Override
    public String toString() {
        //eg: %v0 = call i32 @get_int()
        return irName + " = call i32 @get_int()";
    }
}