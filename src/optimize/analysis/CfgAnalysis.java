package optimize.analysis;

import midend.llvm.instr.BranchInstr;
import midend.llvm.instr.Instr;
import midend.llvm.instr.JumpInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.*;

//控制流图（CFG）分析：计算前驱、后继、可达块和逆后序（RPO）
public class CfgAnalysis {
    private final IrFunction function;
    private final Map<IrBasicBlock, List<IrBasicBlock>> preds = new HashMap<>();
    private final Map<IrBasicBlock, List<IrBasicBlock>> succs = new HashMap<>();
    private final List<IrBasicBlock> rpoBlocks = new ArrayList<>();
    private final Set<IrBasicBlock> reachable = new HashSet<>();

    public CfgAnalysis(IrFunction function) {
        this.function = function;
        build();
    }

    private void build() {
        List<IrBasicBlock> blocks = function.getBasicBlocks();
        for (IrBasicBlock bb : blocks) {
            preds.put(bb, new ArrayList<>());
            succs.put(bb, new ArrayList<>());
        }
        if (blocks.isEmpty())
            return;

        // 扫描每个基本块的终结指令，添加有向边
        for (IrBasicBlock bb : blocks) {
            Instr term = bb.getTerminator();
            if (term instanceof JumpInstr jump) {
                addEdge(bb, jump.getTargetBlock());
            } else if (term instanceof BranchInstr br) {
                addEdge(bb, br.getTrueBlock());
                if (br.getFalseBlock() != br.getTrueBlock())
                    addEdge(bb, br.getFalseBlock());
            }
        }

        // 从入口开始做一次DFS，把未访问到的块自然排除在reachable之外
        List<IrBasicBlock> postOrder = new ArrayList<>();
        dfs(blocks.get(0), postOrder);
        Collections.reverse(postOrder);
        rpoBlocks.addAll(postOrder);
    }

    private void addEdge(IrBasicBlock from, IrBasicBlock to) {
        if (to == null || !preds.containsKey(to))
            return;
        List<IrBasicBlock> s = succs.get(from);
        if (!s.contains(to))
            s.add(to);
        List<IrBasicBlock> p = preds.get(to);
        if (!p.contains(from))
            p.add(from);
    }

    private void dfs(IrBasicBlock bb, List<IrBasicBlock> postOrder) {
        if (!reachable.add(bb))
            return;
        for (IrBasicBlock succ : succs.getOrDefault(bb, Collections.emptyList())) {
            dfs(succ, postOrder);
        }
        postOrder.add(bb);
    }

    public IrFunction getFunction() {
        return function;
    }

    public List<IrBasicBlock> getPreds(IrBasicBlock bb) {
        return preds.getOrDefault(bb, Collections.emptyList());
    }

    public List<IrBasicBlock> getSuccs(IrBasicBlock bb) {
        return succs.getOrDefault(bb, Collections.emptyList());
    }

    public List<IrBasicBlock> getRpoBlocks() {
        return rpoBlocks;
    }

    public Set<IrBasicBlock> getReachableBlocks() {
        return reachable;
    }

    public boolean isReachable(IrBasicBlock bb) {
        return reachable.contains(bb);
    }

    // 将from终结指令中指向oldTarget的分支重定向到newTarget
    public static void redirectTerminator(IrBasicBlock from, IrBasicBlock oldTarget, IrBasicBlock newTarget) {
        Instr term = from.getTerminator();
        if (term instanceof JumpInstr jump) {
            if (jump.getTargetBlock() == oldTarget)
                jump.setOperand(0, newTarget);
        } else if (term instanceof BranchInstr br) {
            if (br.getTrueBlock() == oldTarget)
                br.setOperand(1, newTarget);
            if (br.getFalseBlock() == oldTarget)
                br.setOperand(2, newTarget);
        }
    }
}
