package midend.llvm.instr;

import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.StringJoiner;

/**
 * SSA 形式中的 Phi 指令。
 * <p>
 * 语义：根据控制流进入当前基本块的前驱块，从对应的 (incomingValue, incomingBlock)
 * 二元组中选择本次执行的值。
 * <p>
 * 操作数存储约定（按对存储于 useValueList 中）：
 * - 偶数下标 2*i     : 第 i 个来路的值（IrValue）
 * - 奇数下标 2*i + 1 : 第 i 个来路的前驱基本块（IrBasicBlock）
 * 这种布局能让 Use-Def 链自动跟踪 Phi 对值和基本块的依赖。
 */
public class PhiInstr extends Instr {

    public PhiInstr(String irName, IrType irType) {
        super(irType, irName);
    }

    /**
     * 添加一个 (值, 前驱基本块) 分支对。
     */
    public void addIncoming(IrValue value, IrBasicBlock block) {
        this.addUseValue(value);
        this.addUseValue(block);
    }

    /**
     * 获取当前 Phi 的前驱来路数量。
     */
    public int getIncomingCount() {
        return useValueList.size() / 2;
    }

    public IrValue getIncomingValue(int index) {
        return useValueList.get(index * 2);
    }

    public IrBasicBlock getIncomingBlock(int index) {
        return (IrBasicBlock) useValueList.get(index * 2 + 1);
    }

    public void setIncomingValue(int index, IrValue newValue) {
        setOperand(index * 2, newValue);
    }

    public void setIncomingBlock(int index, IrBasicBlock newBlock) {
        setOperand(index * 2 + 1, newBlock);
    }

    /**
     * 查询指定前驱块对应的来路值（若不存在则返回 null）。
     */
    public IrValue getIncomingValueForBlock(IrBasicBlock block) {
        int count = getIncomingCount();
        for (int i = 0; i < count; i++) {
            if (getIncomingBlock(i) == block) {
                return getIncomingValue(i);
            }
        }
        return null;
    }

    /**
     * 将 Phi 中所有对 oldBlock 的前驱引用替换为 newBlock。
     */
    public void replaceIncomingBlock(IrBasicBlock oldBlock, IrBasicBlock newBlock) {
        int count = getIncomingCount();
        for (int i = 0; i < count; i++) {
            if (getIncomingBlock(i) == oldBlock) {
                setIncomingBlock(i, newBlock);
            }
        }
    }

    /**
     * 删除来自指定前驱块的所有分支项，并安全维护 Use-Def 链。
     */
    public void removeIncomingBlock(IrBasicBlock block) {
        ArrayList<IrValue> keptValues = new ArrayList<>();
        ArrayList<IrBasicBlock> keptBlocks = new ArrayList<>();
        int count = getIncomingCount();
        boolean changed = false;
        for (int i = 0; i < count; i++) {
            IrBasicBlock b = getIncomingBlock(i);
            if (b == block) {
                changed = true;
            } else {
                keptValues.add(getIncomingValue(i));
                keptBlocks.add(b);
            }
        }
        if (!changed) {
            return;
        }
        clearOperands();
        for (int i = 0; i < keptValues.size(); i++) {
            addIncoming(keptValues.get(i), keptBlocks.get(i));
        }
    }

    @Override
    public String toString() {
        StringJoiner joiner = new StringJoiner(", ");
        int count = getIncomingCount();
        for (int i = 0; i < count; i++) {
            IrValue val = getIncomingValue(i);
            IrBasicBlock blk = getIncomingBlock(i);
            joiner.add("[ " + val.getIrName() + ", %" + blk.getIrName() + " ]");
        }
        return irName + " = phi " + irType + " " + joiner;
    }

    @Override
    public void toMips() {
        throw new UnsupportedOperationException("Phi 指令应在退出 SSA 阶段（PhiElimPass）被消除后再生成 MIPS");
    }
}
