package midend.llvm.use;

import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

import java.util.ArrayList;

public class IrUser extends IrValue {
    protected final ArrayList<IrValue> useValueList;

    public IrUser(IrType irType, String irName) {
        super(irType, irName);
        this.useValueList = new ArrayList<>();
    }

    public void addUseValue(IrValue value) {
        useValueList.add(value);
        value.addUse(new IrUse(this, value));

    }

    public ArrayList<IrValue> getUseValueList() {
        return useValueList;
    }
}