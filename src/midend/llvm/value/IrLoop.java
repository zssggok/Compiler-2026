package midend.llvm.value;

public class IrLoop {
    private final IrBasicBlock condBlock;
    private final IrBasicBlock bodyBlock;
    private final IrBasicBlock followBlock;

    public IrLoop(IrBasicBlock condBlock, IrBasicBlock bodyBlock, IrBasicBlock followBlock) {
        this.condBlock = condBlock;
        this.bodyBlock = bodyBlock;
        this.followBlock = followBlock;
    }

    public IrBasicBlock getCondBlock() {
        return condBlock;
    }

    public IrBasicBlock getBodyBlock() {
        return bodyBlock;
    }

    public IrBasicBlock getFollowBlock() {
        return followBlock;
    }
}