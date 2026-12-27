package midend.llvm.instr;

import backend.mips.assembly.MipsJump;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;

public class JumpInstr extends Instr {

    public JumpInstr(IrBasicBlock targetBlock) {
        super(IrBaseType.VOID, null);
        this.addUseValue(targetBlock);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        //eg: br label %b1
        return "br label %" + getTargetBlock().getIrName();
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        new MipsJump(MipsJump.JumpType.J, getTargetBlock().getMipsLabel());
    }

    /*
    Part3:基础读取接口
     */
    public IrBasicBlock getTargetBlock() {
        return (IrBasicBlock) useValueList.get(0);
    }
}