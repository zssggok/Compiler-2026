package midend.llvm.value;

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

    public ArrayList<Instr> getInstrList() {
        return instrList;
    }

    /*
    Part2:函数信息提取
     */
    public IrFunction getIrFunction() {
        return irFunction;
    }


    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();

        builder.append(irName).append(":\n");

        for (Instr instr : instrList) {
            builder.append("    ").append(instr).append("\n");
        }

        return builder.toString();
    }
}