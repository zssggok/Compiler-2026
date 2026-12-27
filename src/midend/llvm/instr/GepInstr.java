package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

public class GepInstr extends Instr {

    public GepInstr(String irName, IrValue pointer, IrValue offset) {
        super(new IrPointerType(getElementType(pointer)), irName);

        this.addUseValue(pointer);
        this.addUseValue(offset);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        IrValue pointer = getPointer();
        IrValue offset = getOffset();
        IrType targetType = ((IrPointerType) pointer.getIrType()).getTargetType();

        //%element = getelementptr inbounds [5 x i32], [5 x i32]* %array, i32 0, i32 2
        StringBuilder builder = new StringBuilder();

        builder.append(irName)
                .append(" = getelementptr inbounds ")
                .append(targetType)
                .append(", ")
                .append(pointer.getIrType())
                .append(" ")
                .append(pointer.getIrName());

        if (targetType instanceof IrArrayType) {
            builder.append(", i32 0");
        }

        builder.append(", ")
                .append(offset.getIrType())
                .append(" ")
                .append(offset.getIrName());

        return builder.toString();
    }

    /*
    Part2:生成Mips
     */
    @Override
    public void toMips() {
        //取得数组首地址
        loadValueToRegister(getPointer(), Register.T0);

        //取得元素下标
        loadValueToRegister(getOffset(), Register.T1);

        //将元素下标转换为字节偏移
        IrType elementType = getElementType(getPointer());
        int elementSize = MipsBuilder.getTypeSize(elementType);

        if (elementSize == 4) {
            new MipsAlu(MipsAlu.AluType.SLL, Register.T1, Register.T1, 2);
        }

        //元素地址 = 首地址 + 字节偏移
        new MipsAlu(MipsAlu.AluType.ADDU, Register.T2, Register.T0, Register.T1);

        //保存本条 GEP 产生的指针值
        saveRegisterResult(this, Register.T2);
    }

    /*
    Part3:基础读取接口
     */
    private static IrType getElementType(IrValue pointer) {
        IrType targetType = ((IrPointerType) pointer.getIrType()).getTargetType();

        if (targetType instanceof IrArrayType arrayType) {
            return arrayType.getElementType();
        }

        return targetType;
    }

    public IrValue getPointer() {
        return useValueList.get(0);
    }

    public IrValue getOffset() {
        return useValueList.get(1);
    }
}