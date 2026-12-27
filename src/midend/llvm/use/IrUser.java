package midend.llvm.use;

import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

import java.util.ArrayList;

public class IrUser extends IrValue {
    //使用的Value的清单
    protected final ArrayList<IrValue> useValueList;

    public IrUser(IrType irType, String irName) {
        super(irType, irName);
        this.useValueList = new ArrayList<>();
    }

    /*
    Part1:使用记录管理
     */
    public void addUseValue(IrValue value) {
        useValueList.add(value);
        if (value != null) {
            value.addUse(new IrUse(this, value));
        }
    }

    public ArrayList<IrValue> getUseValueList() {
        return useValueList;
    }

    /*
    Part2:用于优化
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

    public void clearOperands() {
        for (IrValue value : useValueList) {
            if (value != null) {
                value.removeUseByUser(this);
            }
        }
        useValueList.clear();
    }
}