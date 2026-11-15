package midend.llvm.value;

import midend.llvm.type.IrType;
import midend.llvm.use.IrUse;

import java.util.ArrayList;

public class IrValue {
    protected final IrType irType;
    protected final String irName;
    protected final ArrayList<IrUse> useList;

    public IrValue(IrType irType, String irName) {
        this.irType = irType;
        this.irName = irName;
        this.useList = new ArrayList<>();
    }

    public IrType getIrType() {
        return irType;
    }

    public String getIrName() {
        return irName;
    }

    public void addUse(IrUse use) {
        useList.add(use);
    }

    public ArrayList<IrUse> getUseList() {
        return useList;
    }
}