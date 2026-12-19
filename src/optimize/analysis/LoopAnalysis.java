package optimize.analysis;

import midend.llvm.IrBuilder;
import midend.llvm.instr.Instr;
import midend.llvm.instr.JumpInstr;
import midend.llvm.instr.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.*;

//自然循环检测、循环嵌套树构建与 Preheader 构造
public class LoopAnalysis {

    public static class NaturalLoop {
        private final IrBasicBlock header;
        private final Set<IrBasicBlock> blocks = new LinkedHashSet<>();
        private final List<IrBasicBlock> latches = new ArrayList<>();
        private final List<IrBasicBlock> exits = new ArrayList<>();
        private final List<IrBasicBlock> exitingBlocks = new ArrayList<>();
        private NaturalLoop parentLoop = null;
        private final List<NaturalLoop> subLoops = new ArrayList<>();
        private int depth = 1;

        public NaturalLoop(IrBasicBlock header) {
            this.header = header;
            this.blocks.add(header);
        }

        public IrBasicBlock getHeader() { return header; }
        public Set<IrBasicBlock> getBlocks() { return blocks; }
        public List<IrBasicBlock> getLatches() { return latches; }
        public List<IrBasicBlock> getExits() { return exits; }
        public List<IrBasicBlock> getExitingBlocks() { return exitingBlocks; }
        public NaturalLoop getParentLoop() { return parentLoop; }
        public List<NaturalLoop> getSubLoops() { return subLoops; }
        public int getDepth() { return depth; }
        public boolean contains(IrBasicBlock bb) { return blocks.contains(bb); }

        //若 header 仅有唯一的循环外前驱且该前驱无条件跳到 header，则返回之
        public IrBasicBlock getPreheader(CfgAnalysis cfg) {
            IrBasicBlock candidate = null;
            for (IrBasicBlock pred : cfg.getPreds(header)) {
                if (!blocks.contains(pred)) {
                    if (candidate != null) return null;
                    candidate = pred;
                }
            }
            if (candidate == null) return null;
            List<IrBasicBlock> candSuccs = cfg.getSuccs(candidate);
            return (candSuccs.size() == 1 && candSuccs.get(0) == header) ? candidate : null;
        }
    }

    private final CfgAnalysis cfg;
    private final DomAnalysis dom;
    private final Map<IrBasicBlock, NaturalLoop> headerToLoop = new LinkedHashMap<>();
    private final List<NaturalLoop> loopsInnerFirst = new ArrayList<>();
    private final List<NaturalLoop> topLevelLoops = new ArrayList<>();
    private final Map<IrBasicBlock, NaturalLoop> blockToInnerLoop = new HashMap<>();

    public LoopAnalysis(IrFunction function) { this(new DomAnalysis(function)); }

    public LoopAnalysis(DomAnalysis dom) {
        this.dom = dom;
        this.cfg = dom.getCfg();
        build();
    }

    private void build() {
        List<IrBasicBlock> rpo = cfg.getRpoBlocks();
        if (rpo.isEmpty()) return;

        /*
        Part1:识别回边 u -> h（h 支配 u）并逆向收集循环体
         */
        for (IrBasicBlock u : rpo) {
            for (IrBasicBlock h : cfg.getSuccs(u)) {
                if (dom.dominates(h, u)) {
                    NaturalLoop loop = headerToLoop.computeIfAbsent(h, NaturalLoop::new);
                    if (!loop.latches.contains(u)) loop.latches.add(u);
                    collectLoopBlocks(loop, u);
                }
            }
        }
        if (headerToLoop.isEmpty()) return;

        /*
        Part2:按包含关系构建循环嵌套树与内层优先序
         */
        List<NaturalLoop> allLoops = new ArrayList<>(headerToLoop.values());
        for (NaturalLoop loop : allLoops) {
            NaturalLoop bestParent = null;
            for (NaturalLoop cand : allLoops) {
                if (cand != loop && cand.blocks.contains(loop.header) && cand.blocks.size() > loop.blocks.size()) {
                    if (bestParent == null || cand.blocks.size() < bestParent.blocks.size()) bestParent = cand;
                }
            }
            if (bestParent != null) {
                loop.parentLoop = bestParent;
                bestParent.subLoops.add(loop);
            } else {
                topLevelLoops.add(loop);
            }
        }
        for (NaturalLoop top : topLevelLoops) assignDepthAndOrder(top, 1);

        /*
        Part3:计算退出块/出口块与块到最内层循环的映射
         */
        for (NaturalLoop loop : loopsInnerFirst) {
            for (IrBasicBlock bb : loop.blocks) {
                blockToInnerLoop.putIfAbsent(bb, loop);
                for (IrBasicBlock succ : cfg.getSuccs(bb)) {
                    if (!loop.blocks.contains(succ)) {
                        if (!loop.exitingBlocks.contains(bb)) loop.exitingBlocks.add(bb);
                        if (!loop.exits.contains(succ)) loop.exits.add(succ);
                    }
                }
            }
        }
    }

    private void collectLoopBlocks(NaturalLoop loop, IrBasicBlock latch) {
        if (latch == loop.header) return;
        ArrayDeque<IrBasicBlock> worklist = new ArrayDeque<>();
        if (loop.blocks.add(latch)) worklist.push(latch);
        while (!worklist.isEmpty()) {
            IrBasicBlock curr = worklist.pop();
            for (IrBasicBlock pred : cfg.getPreds(curr)) {
                if (cfg.isReachable(pred) && loop.blocks.add(pred)) worklist.push(pred);
            }
        }
    }

    private void assignDepthAndOrder(NaturalLoop loop, int depth) {
        loop.depth = depth;
        for (NaturalLoop sub : loop.subLoops) assignDepthAndOrder(sub, depth + 1);
        loopsInnerFirst.add(loop);
    }

    public List<NaturalLoop> getLoopsInnerFirst() { return loopsInnerFirst; }
    public List<NaturalLoop> getTopLevelLoops() { return topLevelLoops; }
    public NaturalLoop getInnerLoop(IrBasicBlock bb) { return blockToInnerLoop.get(bb); }
    public int getLoopDepth(IrBasicBlock bb) {
        NaturalLoop loop = blockToInnerLoop.get(bb);
        return loop == null ? 0 : loop.depth;
    }
    public CfgAnalysis getCfg() { return cfg; }
    public DomAnalysis getDom() { return dom; }

    /*
    Part4:确保循环拥有唯一专用 Preheader（无则创建并重写 header 中的 Phi）
     */
    public static IrBasicBlock ensurePreheader(NaturalLoop loop, IrFunction function, CfgAnalysis cfg) {
        IrBasicBlock existing = loop.getPreheader(cfg);
        if (existing != null) return existing;

        IrBasicBlock header = loop.getHeader();
        List<IrBasicBlock> outsidePreds = new ArrayList<>();
        for (IrBasicBlock pred : cfg.getPreds(header)) {
            if (!loop.contains(pred)) outsidePreds.add(pred);
        }
        if (outsidePreds.isEmpty()) {
            IrBasicBlock preheader = new IrBasicBlock(IrBuilder.nextOptBlockName("preheader"), function);
            preheader.addInstr(new JumpInstr(header));
            function.getBasicBlocks().add(0, preheader);
            return preheader;
        }

        IrBasicBlock preheader = new IrBasicBlock(IrBuilder.nextOptBlockName("preheader"), function);
        function.addBasicBlockBefore(header, preheader);
        for (IrBasicBlock pred : outsidePreds) CfgAnalysis.redirectTerminator(pred, header, preheader);

        for (Instr instr : header.getInstrList()) {
            if (!(instr instanceof PhiInstr phi)) break;
            if (outsidePreds.size() == 1) {
                phi.replaceIncomingBlock(outsidePreds.get(0), preheader);
            } else {
                PhiInstr prePhi = new PhiInstr(IrBuilder.nextOptVarName(), phi.getIrType());
                boolean allSame = true;
                IrValue firstVal = null;
                for (IrBasicBlock pred : outsidePreds) {
                    IrValue v = phi.getIncomingValueForBlock(pred);
                    if (v != null) {
                        prePhi.addIncoming(v, pred);
                        if (firstVal == null) firstVal = v;
                        else if (firstVal != v) allSame = false;
                        phi.removeIncomingBlock(pred);
                    }
                }
                if (firstVal != null) {
                    if (allSame) {
                        prePhi.clearOperands();
                        phi.addIncoming(firstVal, preheader);
                    } else {
                        preheader.addInstr(prePhi);
                        phi.addIncoming(prePhi, preheader);
                    }
                }
            }
        }

        preheader.addInstr(new JumpInstr(header));
        for (NaturalLoop parent = loop.parentLoop; parent != null; parent = parent.parentLoop) {
            parent.blocks.add(preheader);
        }
        return preheader;
    }
}
