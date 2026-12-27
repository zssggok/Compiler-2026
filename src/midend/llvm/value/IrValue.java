package midend.llvm.value;

import midend.llvm.type.IrType;
import midend.llvm.use.IrUse;

import java.util.ArrayList;
import java.util.function.Predicate;

public class IrValue {
    protected final IrType irType;
    protected String irName;
    //记录使用这个value的对象
    protected final ArrayList<IrUse> useList;

    public IrValue(IrType irType, String irName) {
        this.irType = irType;
        this.irName = irName;
        this.useList = new ArrayList<>();
    }

    /*
    Part1:用于普通后端
     */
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

    /*
    Part2:用于优化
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

    /*
    Part3:基础读取接口
     */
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

}