package midend.llvm.instr;

import backend.mips.Register;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

/**
 * 退出 SSA（Phi 消除）阶段生成的显式拷贝指令：dst <- src。
 * <p>
 * 与普通 SSA 指令不同，MoveInstr 显式指定目标虚拟寄存器（通常是原 Phi 指令对象或临时中转槽）
 * 以及源操作数，方便后续图着色寄存器分配器执行 Copy Coalescing（拷贝合并），
 * 把绝大多数由 Phi 转换而来的寄存器传送直接合并为零开销。
 */
public class MoveInstr extends Instr {

    public MoveInstr(IrValue dst, IrValue src) {
        super(IrBaseType.VOID, null);
        // 约定：useValueList[0] 为 dst，useValueList[1] 为 src
        this.addUseValue(dst);
        this.addUseValue(src);
    }

    public IrValue getDst() {
        return useValueList.get(0);
    }

    public IrValue getSrc() {
        return useValueList.get(1);
    }

    @Override
    public String toString() {
        return "move " + getDst().getIrName() + ", " + getSrc().getIrName();
    }

    @Override
    public void toMips() {
        loadValueToRegister(getSrc(), Register.T0);
        saveRegisterResult(getDst(), Register.T0);
    }
}
