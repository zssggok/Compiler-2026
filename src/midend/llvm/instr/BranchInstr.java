package midend.llvm.instr;

import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

public class BranchInstr extends Instr {

    // condition 必须是 i1 类型
    public BranchInstr(IrValue condition, IrBasicBlock trueBlock, IrBasicBlock falseBlock) {
        super(IrBaseType.VOID, null);

        this.addUseValue(condition);
        this.addUseValue(trueBlock);
        this.addUseValue(falseBlock);
    }

    public IrValue getCondition() {
        return useValueList.get(0);
    }

    public IrBasicBlock getTrueBlock() {
        return (IrBasicBlock) useValueList.get(1);
    }

    public IrBasicBlock getFalseBlock() {
        return (IrBasicBlock) useValueList.get(2);
    }

    @Override
    public String toString() {
        //eg: br i1 %v0, label %b1, label %b2
        return "br i1 " + getCondition().getIrName() + ", label %" + getTrueBlock().getIrName() + ", label %" + getFalseBlock().getIrName();
    }
}