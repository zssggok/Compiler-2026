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

    public void toMips() {
        throw new UnsupportedOperationException("尚未实现 MIPS 转换：" + getClass().getSimpleName());
    }

    public String getMipsLabel() {
        if (irName.startsWith("@") || irName.startsWith("%")) {
            return irName.substring(1);
        }
        else {
            return irName;
        }
    }

}