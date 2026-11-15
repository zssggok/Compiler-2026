package midend.llvm.instr.io;

import midend.llvm.instr.Instr;
import midend.llvm.type.IrType;

public abstract class IoInstr extends Instr {

    public IoInstr(IrType irType, String irName) {
        super(irType, irName);
    }
}