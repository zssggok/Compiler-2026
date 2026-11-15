package midend.llvm.constant;

import midend.llvm.type.IrArrayType;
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

    public int getArraySize() {
        return arraySize;
    }

    public ArrayList<IrConstant> getInitialValues() {
        return initialValues;
    }

    @Override
    public String toString() {
        StringJoiner values = new StringJoiner(", ", "[", "]");

        for (IrConstant value : initialValues) {
            values.add(value.toString());
        }

        return irType + " " + values;
    }
}