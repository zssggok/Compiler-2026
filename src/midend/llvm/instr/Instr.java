package midend.llvm.instr;

import midend.llvm.type.IrType;
import midend.llvm.use.IrUser;
import midend.llvm.value.IrBasicBlock;

public abstract class Instr extends IrUser {
    private IrBasicBlock inBasicBlock;

    public Instr(IrType irType, String irName) {
        super(irType, irName);
    }

    public void setInBasicBlock(IrBasicBlock inBasicBlock) {
        this.inBasicBlock = inBasicBlock;
    }

    public IrBasicBlock getInBasicBlock() {
        return inBasicBlock;
    }

    @Override
    public abstract String toString();
}