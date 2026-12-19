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
        if (value != null) {
            value.addUse(new IrUse(this, value));
        }
    }

    public ArrayList<IrValue> getUseValueList() {
        return useValueList;
    }

    /**
     * 将第 index 个操作数替换为 newValue，同时维护旧值与新值的 useList。
     */
    public void setOperand(int index, IrValue newValue) {
        IrValue oldValue = useValueList.get(index);
        if (oldValue == newValue) {
            return;
        }
        if (oldValue != null) {
            // 仅移除一条对应的 IrUse（同一指令可能多次使用同一个操作数）
            ArrayList<IrUse> oldUses = oldValue.getUseList();
            for (int i = 0; i < oldUses.size(); i++) {
                if (oldUses.get(i).getUser() == this) {
                    oldUses.remove(i);
                    break;
                }
            }
        }
        useValueList.set(index, newValue);
        if (newValue != null) {
            newValue.addUse(new IrUse(this, newValue));
        }
    }

    /**
     * 将当前指令中所有等于 oldValue 的操作数替换为 newValue。
     */
    public void replaceOperand(IrValue oldValue, IrValue newValue) {
        if (oldValue == newValue) {
            return;
        }
        for (int i = 0; i < useValueList.size(); i++) {
            if (useValueList.get(i) == oldValue) {
                setOperand(i, newValue);
            }
        }
    }

    /**
     * 移除所有操作数引用（在删除指令前调用，避免留下悬挂的 Use 边）。
     */
    public void clearOperands() {
        for (IrValue value : useValueList) {
            if (value != null) {
                value.removeUseByUser(this);
            }
        }
        useValueList.clear();
    }
}