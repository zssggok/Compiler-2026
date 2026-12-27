package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.fake.MarsLi;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;

public class AllocateInstr extends Instr {
    private final IrType targetType;

    public AllocateInstr(String irName, IrType targetType) {
        super(new IrPointerType(targetType), irName);
        this.targetType = targetType;
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        //eg: %v1 = alloca [5 x i32]
        return irName + " = alloca " + targetType;
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        //这里存的是指向对象的指针，真正的对象空间已经在enterFunction的时候确定了
        int objectOffset = MipsBuilder.getObjectOffset(this);

        //计算对象地址：当前函数的栈基准 + 对象偏移
        new MarsLi(Register.T0, objectOffset);
        new MipsAlu(MipsAlu.AluType.ADDU, Register.T0, Register.SP, Register.T0);

        //alloca的结果是指针，将这个地址保存到结果栈槽
        saveRegisterResult(this, Register.T0);
    }

    /*
    Part3:基础读取接口
     */
    public IrType getTargetType() {
        return targetType;
    }
}
