package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsBranch;
import backend.mips.assembly.MipsJump;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

public class BranchInstr extends Instr {

    public BranchInstr(IrValue condition, IrBasicBlock trueBlock, IrBasicBlock falseBlock) {
        super(IrBaseType.VOID, null);

        this.addUseValue(condition);
        this.addUseValue(trueBlock);
        this.addUseValue(falseBlock);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        //eg: br i1 %v0, label %b1, label %b2
        return "br i1 " + getCondition().getIrName() + ", label %" + getTrueBlock().getIrName() + ", label %" + getFalseBlock().getIrName();
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        // 读取条件值
        loadValueToRegister(getCondition(), Register.T0);

        // 条件非零时，跳转到真分支
        new MipsBranch(MipsBranch.BranchType.BNE, Register.T0, Register.ZERO, getTrueBlock().getMipsLabel());

        //条件为零时，跳转到假分支
        new MipsJump(MipsJump.JumpType.J, getFalseBlock().getMipsLabel());
    }

    /*
    Part3:基础读取接口
     */
    public IrValue getCondition() {
        return useValueList.get(0);
    }

    public IrBasicBlock getTrueBlock() {
        return (IrBasicBlock) useValueList.get(1);
    }

    public IrBasicBlock getFalseBlock() {
        return (IrBasicBlock) useValueList.get(2);
    }
}