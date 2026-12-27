package midend.llvm.constant;

import backend.mips.assembly.data.MipsAlign;
import backend.mips.assembly.data.MipsByte;
import backend.mips.assembly.data.MipsWord;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrType;

import java.util.ArrayList;
import java.util.StringJoiner;

public class IrConstantArray extends IrConstant {
    private final int arraySize;
    private final ArrayList<IrConstant> initialValues;

    public IrConstantArray(int arraySize, IrType elementType, ArrayList<IrConstant> initialValues) {
        super(new IrArrayType(arraySize, elementType), null);
        this.arraySize = arraySize;
        this.initialValues = new ArrayList<>(initialValues);
    }

    /*
    Part1:生成LLVM
     */
    @Override
    public String toString() {
        StringJoiner values = new StringJoiner(", ", "[", "]");

        for (IrConstant value : initialValues) {
            values.add(value.toString());
        }

        return irType + " " + values;
    }

    /*
    Part2:生成data段的申明
     */
    @Override
    public void mipsDeclare(String label) {
        IrArrayType arrayType = (IrArrayType) irType;
        IrType elementType = arrayType.getElementType();

        //提取initialValues的元素
        ArrayList<Integer> values = new ArrayList<>();
        for (int i = 0; i < arraySize; i++) {
            int value = 0;
            if (i < initialValues.size()) {
                IrConstant constant = initialValues.get(i);

                if (constant instanceof IrConstantInt ) {
                    IrConstantInt intConstant =  (IrConstantInt) constant;
                    value = intConstant.getValue();
                } else if (constant instanceof IrConstantChar) {
                    IrConstantChar charConstant =  (IrConstantChar) constant;
                    value = charConstant.getValue();
                } else {
                    throw new IllegalArgumentException("不支持的数组初始值类型：" + constant.getClass().getSimpleName());
                }
            }
            values.add(value);
        }

        if (elementType == IrBaseType.INT32) {
            new MipsAlign(2);
            new MipsWord(label, values);
        } else if (elementType == IrBaseType.INT8) {
            new MipsByte(label, values);
        } else {
            throw new IllegalArgumentException("不支持的数组元素类型：" + elementType);
        }
    }

    /*
    Part3:基础读取接口
     */
    public int getArraySize() {
        return arraySize;
    }

    public ArrayList<IrConstant> getInitialValues() {
        return initialValues;
    }
}