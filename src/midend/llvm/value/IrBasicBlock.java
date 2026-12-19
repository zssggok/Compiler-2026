package midend.llvm.value;

import backend.mips.assembly.MipsLabel;
import midend.llvm.instr.Instr;
import midend.llvm.type.IrBasicBlockType;

import java.util.ArrayList;

public class IrBasicBlock extends IrValue {
    private final ArrayList<Instr> instrList;
    private final IrFunction irFunction;

    public IrBasicBlock(String irName, IrFunction irFunction) {
        super(IrBasicBlockType.LABEL, irName);
        this.instrList = new ArrayList<>();
        this.irFunction = irFunction;
    }

    /*
    Part1:指令添加
     */
    public void addInstr(Instr instr) {
        instrList.add(instr);
        instr.setInBasicBlock(this);
    }

    public void addInstrAtHead(Instr instr) {
        instrList.add(0, instr);
        instr.setInBasicBlock(this);
    }

    public void addInstrAt(int index, Instr instr) {
        instrList.add(index, instr);
        instr.setInBasicBlock(this);
    }

    /**
     * 在基本块末尾终结指令（br/ret）之前插入一条指令；若块为空或无终结指令则追加到末尾。
     */
    public void addInstrBeforeTerminator(Instr instr) {
        if (!instrList.isEmpty() && instrList.get(instrList.size() - 1).isTerminator()) {
            instrList.add(instrList.size() - 1, instr);
        } else {
            instrList.add(instr);
        }
        instr.setInBasicBlock(this);
    }

    /**
     * 从基本块中移除指令并清理其操作数 Use 关系。
     */
    public void removeInstr(Instr instr) {
        if (instrList.remove(instr)) {
            instr.clearOperands();
            instr.setInBasicBlock(null);
        }
    }

    /**
     * 仅从基本块列表摘除指令（保留操作数，用于指令移动如 LICM/GCM）。
     */
    public void detachInstr(Instr instr) {
        if (instrList.remove(instr)) {
            instr.setInBasicBlock(null);
        }
    }

    public Instr getTerminator() {
        if (instrList.isEmpty()) {
            return null;
        }
        Instr last = instrList.get(instrList.size() - 1);
        return last.isTerminator() ? last : null;
    }

    public ArrayList<Instr> getInstrList() {
        return instrList;
    }

    /*
    Part2:函数信息提取
     */
    public IrFunction getIrFunction() {
        return irFunction;
    }

    /*
    Part3:输出LLVM
     */
    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();

        builder.append(irName).append(":\n");

        for (Instr instr : instrList) {
            builder.append("    ").append(instr).append("\n");
        }

        return builder.toString();
    }

    /*
    Part4:转化为Mips
     */
    @Override
    public void toMips() {
        //基本块标签
        new MipsLabel(getMipsLabel());

        //按原有顺序转换块内指令
        for (Instr instr : instrList) {
            instr.toMips();
        }
    }
}