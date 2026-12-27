package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsLsu;
import backend.mips.assembly.fake.MarsLa;
import backend.mips.assembly.fake.MarsLi;
import midend.llvm.constant.IrConstantChar;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.constant.IrConstantString;
import midend.llvm.type.IrType;
import midend.llvm.use.IrUser;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrValue;

public abstract class Instr extends IrUser {
    private IrBasicBlock inBasicBlock;

    public Instr(IrType irType, String irName) {
        super(irType, irName);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public abstract String toString();

    /*
    Part2:生成Mips
     */
    protected void loadValueToRegister(IrValue value, Register target) {
        if (value instanceof IrConstantInt intConstant) {
            //整数常量：直接放入寄存器
            new MarsLi(target, intConstant.getValue());
            return;
        }
        else if (value instanceof IrConstantChar charConstant) {
            //字符常量：直接放入寄存器
            new MarsLi(target, charConstant.getValue());
            return;
        }
        else if (value instanceof IrGlobalValue || value instanceof IrConstantString) {
            //全局对象、字符串：取得其地址
            new MarsLa(target, value.getMipsLabel());
            return;
        }
        else {
            // 其余操作数：从已经分配的栈槽读取
            Integer offset = MipsBuilder.getStackValueOffset(value);
            new MipsLsu(MipsLsu.LsuType.LW, target, Register.SP, offset);
        }
    }

    protected void saveRegisterResult(IrValue value, Register source) {
        int offset = MipsBuilder.allocateStackForValue(value);
        new MipsLsu(MipsLsu.LsuType.SW, source, Register.SP, offset);
    }

    /*
    Part3:用于代码优化
     */
    public void setInBasicBlock(IrBasicBlock inBasicBlock) {
        this.inBasicBlock = inBasicBlock;
    }

    public IrBasicBlock getInBasicBlock() {
        return inBasicBlock;
    }


    public boolean isTerminator() {
        return this instanceof JumpInstr || this instanceof BranchInstr || this instanceof ReturnInstr;
    }

    public void eraseFromParent() {
        if (inBasicBlock != null) {
            inBasicBlock.removeInstr(this);
        } else {
            clearOperands();
        }
    }
}