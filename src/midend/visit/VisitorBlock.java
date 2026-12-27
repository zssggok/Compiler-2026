package midend.visit;

import frontend.ast.block.Block;
import frontend.ast.block.BlockItem;
import midend.llvm.IrBuilder;

public class VisitorBlock {
    public static void visitBlock(Block block) {
        for (BlockItem blockItem : block.getBlockItems()) {
            //当前路径已经结束，不继续往这个基本块添加指令
            if (IrBuilder.isCurrentBlockTerminated()) {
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
}