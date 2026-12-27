package midend.llvm.value;

import backend.mips.assembly.MipsLabel;
import midend.llvm.instr.Instr;
import midend.llvm.type.IrBasicBlockType;

import java.util.ArrayList;

public class IrBasicBlock extends IrValue {
    private final ArrayList<Instr> instrList;

    public IrBasicBlock(String irName) {
        super(IrBasicBlockType.LABEL, irName);
        this.instrList = new ArrayList<>();
    }

    /*
    Part1:指令添加
     */
    public void addInstr(Instr instr) {
        instrList.add(instr);
        instr.setInBasicBlock(this);
    }

    public ArrayList<Instr> getInstrList() {
        return instrList;
    }

    //以下专用于代码优化
    public void addInstrAtHead(Instr instr) {
        instrList.add(0, instr);
        instr.setInBasicBlock(this);
    }

    public void addInstrAt(int index, Instr instr) {
        instrList.add(index, instr);
        instr.setInBasicBlock(this);
    }

    public void addInstrBeforeTerminator(Instr instr) {
        if (!instrList.isEmpty() && instrList.get(instrList.size() - 1).isTerminator()) {
            instrList.add(instrList.size() - 1, instr);
        } else {
            instrList.add(instr);
        }
        instr.setInBasicBlock(this);
    }

    public void removeInstr(Instr instr) {
        if (instrList.remove(instr)) {
            instr.clearOperands();
            instr.setInBasicBlock(null);
        }
    }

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

    /*
    Part2:输出LLVM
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
    Part3:转化为Mips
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