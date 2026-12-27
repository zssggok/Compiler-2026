package midend.visit;

import frontend.ast.block.Block;
import frontend.ast.block.BlockItem;
import midend.llvm.IrBuilder;
import midend.llvm.instr.BranchInstr;
import midend.llvm.instr.Instr;
import midend.llvm.instr.JumpInstr;
import midend.llvm.instr.ReturnInstr;

import java.util.ArrayList;

public class VisitorBlock {
    public static void visitBlock(Block block) {
        for (BlockItem blockItem : block.getBlockItems()) {
            //当前路径已经结束，不继续往这个基本块添加指令
            if (isCurrentBlockTerminated()) {
                break;
            }
            visitBlockItem(blockItem);
        }
    }

    public static void visitBlockItem(BlockItem blockItem) {
        if (blockItem.isDecl()) {
            VisitorDecl.visitDecl(blockItem.getDecl());
        } else {
            VisitorStmt.visitStmt(blockItem.getStmt());
        }
    }

    public static boolean isCurrentBlockTerminated() {
        //判断这个基本块是不是已经结束了
        ArrayList<Instr> instructions = IrBuilder.getCurrentBasicBlock().getInstrList();

        if (instructions.isEmpty()) {
            return false;
        }

        Instr last = instructions.get(instructions.size() - 1);

        return last instanceof ReturnInstr || last instanceof JumpInstr;
    }
}