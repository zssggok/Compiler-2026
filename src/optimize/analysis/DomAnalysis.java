package optimize.analysis;

import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.*;

//支配树与支配边界分析（Cooper-Harvey-Kennedy 迭代算法 + DFS 时间戳 O(1) 判定）
public class DomAnalysis {
    private final CfgAnalysis cfg;
    private final Map<IrBasicBlock, Integer> rpoIndex = new HashMap<>();
    private final Map<IrBasicBlock, IrBasicBlock> idom = new HashMap<>();
    private final Map<IrBasicBlock, List<IrBasicBlock>> domChildren = new HashMap<>();
    private final Map<IrBasicBlock, Integer> domDepth = new HashMap<>();
    private final Map<IrBasicBlock, Set<IrBasicBlock>> domFrontier = new HashMap<>();
    private final Map<IrBasicBlock, Integer> tin = new HashMap<>();
    private final Map<IrBasicBlock, Integer> tout = new HashMap<>();
    private int timer = 0;

    public DomAnalysis(IrFunction function) {
        this(new CfgAnalysis(function));
    }

    public DomAnalysis(CfgAnalysis cfg) {
        this.cfg = cfg;
        build();
    }

    private void build() {
        List<IrBasicBlock> rpo = cfg.getRpoBlocks();
        if (rpo.isEmpty())
            return;
        for (int i = 0; i < rpo.size(); i++) {
            IrBasicBlock bb = rpo.get(i);
            rpoIndex.put(bb, i);
            domChildren.put(bb, new ArrayList<>());
            domFrontier.put(bb, new LinkedHashSet<>());
        }

        IrBasicBlock entry = rpo.get(0);
        idom.put(entry, entry);

        /*
         * Part1:迭代计算直接支配者 idom
         */
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 1; i < rpo.size(); i++) {
                IrBasicBlock bb = rpo.get(i);
                IrBasicBlock newIdom = null;
                for (IrBasicBlock pred : cfg.getPreds(bb)) {
                    if (!idom.containsKey(pred))
                        continue;
                    newIdom = (newIdom == null) ? pred : intersect(pred, newIdom);
                }
                if (newIdom != null && idom.get(bb) != newIdom) {
                    idom.put(bb, newIdom);
                    changed = true;
                }
            }
        }

        /*
         * Part2:构建支配树与DFS时间戳
         */
        for (int i = 1; i < rpo.size(); i++) {
            IrBasicBlock bb = rpo.get(i);
            IrBasicBlock parent = idom.get(bb);
            if (parent != null && parent != bb)
                domChildren.get(parent).add(bb);
        }
        dfsDomTree(entry, 0);

        /*
         * Part3:计算支配边界DF
         */
        for (IrBasicBlock bb : rpo) {
            List<IrBasicBlock> preds = cfg.getPreds(bb);
            int reachablePreds = 0;
            for (IrBasicBlock p : preds)
                if (idom.containsKey(p))
                    reachablePreds++;
            if (reachablePreds < 2)
                continue;

            IrBasicBlock bbIdom = idom.get(bb);
            for (IrBasicBlock p : preds) {
                if (!idom.containsKey(p))
                    continue;
                IrBasicBlock runner = p;
                while (runner != null && runner != bbIdom) {
                    domFrontier.get(runner).add(bb);
                    if (runner == idom.get(runner))
                        break;
                    runner = idom.get(runner);
                }
            }
        }
    }

    private IrBasicBlock intersect(IrBasicBlock b1, IrBasicBlock b2) {
        IrBasicBlock f1 = b1, f2 = b2;
        while (f1 != f2) {
            while (rpoIndex.get(f1) > rpoIndex.get(f2))
                f1 = idom.get(f1);
            while (rpoIndex.get(f2) > rpoIndex.get(f1))
                f2 = idom.get(f2);
        }
        return f1;
    }

    private void dfsDomTree(IrBasicBlock bb, int depth) {
        domDepth.put(bb, depth);
        tin.put(bb, ++timer);
        for (IrBasicBlock child : domChildren.getOrDefault(bb, Collections.emptyList())) {
            dfsDomTree(child, depth + 1);
        }
        tout.put(bb, ++timer);
    }

    public CfgAnalysis getCfg() {
        return cfg;
    }

    public IrBasicBlock getIdom(IrBasicBlock bb) {
        // 入口块返回 null，便于判断根
        IrBasicBlock d = idom.get(bb);
        return (d == bb) ? null : d;
    }

    public List<IrBasicBlock> getDomChildren(IrBasicBlock bb) {
        return domChildren.getOrDefault(bb, Collections.emptyList());
    }

    public int getDomDepth(IrBasicBlock bb) {
        return domDepth.getOrDefault(bb, 0);
    }

    public Set<IrBasicBlock> getDomFrontier(IrBasicBlock bb) {
        return domFrontier.getOrDefault(bb, Collections.emptySet());
    }

    public boolean dominates(IrBasicBlock a, IrBasicBlock b) {
        Integer inA = tin.get(a), inB = tin.get(b);
        return inA != null && inB != null && inA <= inB && tout.get(b) <= tout.get(a);
    }

    public boolean strictlyDominates(IrBasicBlock a, IrBasicBlock b) {
        return a != b && dominates(a, b);
    }

    public IrBasicBlock findLca(IrBasicBlock a, IrBasicBlock b) {
        if (a == null)
            return b;
        if (b == null)
            return a;
        IrBasicBlock x = a, y = b;
        while (getDomDepth(x) > getDomDepth(y))
            x = getIdom(x);
        while (getDomDepth(y) > getDomDepth(x))
            y = getIdom(y);
        while (x != y) {
            x = getIdom(x);
            y = getIdom(y);
        }
        return x;
    }
}
