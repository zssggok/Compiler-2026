package midend.llvm.value;

import midend.llvm.type.IrType;
import midend.llvm.use.IrUse;

import java.util.ArrayList;
import java.util.function.Predicate;

public class IrValue {
    protected final IrType irType;
    protected String irName;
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

    public void setIrName(String irName) {
        this.irName = irName;
    }

    public void addUse(IrUse use) {
        useList.add(use);
    }

    public void removeUse(IrUse use) {
        useList.remove(use);
    }

    public void removeUseByUser(midend.llvm.use.IrUser user) {
        useList.removeIf(use -> use.getUser() == user);
    }

    public ArrayList<IrUse> getUseList() {
        return useList;
    }

    /**
     * 将所有对当前 IrValue 的引用替换为 newValue，并同步维护双向 Use-Def 链。
     */
    public void replaceAllUsesWith(IrValue newValue) {
        if (this == newValue) {
            return;
        }
        // 复制快照，避免遍历过程中修改 useList 触发并发修改异常
        ArrayList<IrUse> snapshot = new ArrayList<>(useList);
        for (IrUse use : snapshot) {
            use.getUser().replaceOperand(this, newValue);
        }
    }

    /**
     * 仅对满足条件 filter 的使用者，将其中对当前值的引用替换为 newValue。
     */
    public void replaceUsesWithIf(IrValue newValue, Predicate<midend.llvm.use.IrUser> filter) {
        if (this == newValue) {
            return;
        }
        ArrayList<IrUse> snapshot = new ArrayList<>(useList);
        for (IrUse use : snapshot) {
            if (filter.test(use.getUser())) {
                use.getUser().replaceOperand(this, newValue);
            }
        }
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