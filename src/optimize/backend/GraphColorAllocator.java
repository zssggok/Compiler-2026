package optimize.backend;

import backend.mips.Register;
import midend.llvm.instr.*;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrParameter;
import midend.llvm.value.IrValue;
import optimize.analysis.CfgAnalysis;
import optimize.analysis.LivenessAnalysis;
import optimize.analysis.LoopAnalysis;

import java.util.*;

//图着色全局寄存器分配（Chaitin-Briggs + BitSet 加速 + 循环加权代价 + 跨调用感知 + Move 前瞻合并）
public class GraphColorAllocator {

    public static final List<Register> CALLEE_SAVED_REGS = List.of(
            Register.S0, Register.S1, Register.S2, Register.S3,
            Register.S4, Register.S5, Register.S6, Register.S7, Register.FP);

    public static final List<Register> CALLER_SAVED_REGS = List.of(
            Register.T0, Register.T1, Register.T2, Register.T3,
            Register.T4, Register.T5, Register.T6, Register.T7, Register.V1);

    public static final int K = CALLEE_SAVED_REGS.size() + CALLER_SAVED_REGS.size();
    private static final int MAX_CANDIDATES = 2048;
    private static final long LIVENESS_BIT_LIMIT = 32L * 1024 * 1024;

    public static class AllocationResult {
        public final Map<IrValue, Register> regMap = new HashMap<>();
        public final Set<IrValue> spilled = new LinkedHashSet<>();
        public final List<Register> usedCalleeSaved = new ArrayList<>();
        public boolean hasCall = false;
        public final Map<CallInstr, List<Register>> callerSaveAtCall = new HashMap<>();
    }

    public static AllocationResult allocate(IrFunction function, Set<Instr> foldedInstrs) {
        AllocationResult result = new AllocationResult();
        if (function.getBasicBlocks().isEmpty()) return result;
        Set<Instr> folded = foldedInstrs != null ? foldedInstrs : Collections.emptySet();

        CfgAnalysis cfg = new CfgAnalysis(function);
        List<IrBasicBlock> rpo = cfg.getRpoBlocks();
        LoopAnalysis loopAnalysis = rpo.size() <= 2048 ? new LoopAnalysis(function) : null;

        /*
        Part1:统计循环加权溢出代价，超大规模函数截断保留最热 MAX_CANDIDATES 个变量
         */
        Map<IrValue, Double> spillCost = new LinkedHashMap<>();
        List<IrParameter> params = function.getParameterList();
        for (IrParameter p : params) spillCost.put(p, 2.0);
        for (IrBasicBlock bb : rpo) {
            int depth = loopAnalysis != null ? Math.min(loopAnalysis.getLoopDepth(bb), 6) : 0;
            double weight = Math.pow(10.0, depth);
            for (Instr instr : bb.getInstrList()) {
                if (folded.contains(instr)) continue;
                if (instr instanceof CallInstr) result.hasCall = true;
                IrValue def = LivenessAnalysis.getDef(instr);
                if (def != null) spillCost.merge(def, weight, Double::sum);
                for (IrValue u : LivenessAnalysis.getEffectiveUses(instr, folded)) spillCost.merge(u, weight, Double::sum);
            }
        }
        if (spillCost.isEmpty()) return result;

        List<IrValue> allVars = new ArrayList<>(spillCost.keySet());
        List<IrValue> candidates;
        if (allVars.size() > MAX_CANDIDATES) {
            allVars.sort((a, b) -> Double.compare(spillCost.get(b), spillCost.get(a)));
            candidates = new ArrayList<>(allVars.subList(0, MAX_CANDIDATES));
            result.spilled.addAll(allVars.subList(MAX_CANDIDATES, allVars.size()));
        } else {
            candidates = allVars;
        }

        int n = candidates.size(), numBlocks = rpo.size();
        if ((long) n * numBlocks > LIVENESS_BIT_LIMIT) {
            result.spilled.addAll(candidates);
            return result;
        }

        Map<IrValue, Integer> idMap = new HashMap<>(n * 2);
        for (int i = 0; i < n; i++) idMap.put(candidates.get(i), i);
        Map<IrBasicBlock, Integer> bbToIdx = new HashMap<>(numBlocks * 2);
        for (int i = 0; i < numBlocks; i++) bbToIdx.put(rpo.get(i), i);

        /*
        Part2:BitSet 反向活跃变量分析
         */
        BitSet[] useBits = new BitSet[numBlocks], defBits = new BitSet[numBlocks];
        BitSet[] liveIn = new BitSet[numBlocks], liveOut = new BitSet[numBlocks];
        for (int bi = 0; bi < numBlocks; bi++) {
            BitSet u = new BitSet(n), d = new BitSet(n);
            for (Instr instr : rpo.get(bi).getInstrList()) {
                if (folded.contains(instr)) continue;
                for (IrValue op : LivenessAnalysis.getEffectiveUses(instr, folded)) {
                    Integer id = idMap.get(op);
                    if (id != null && !d.get(id)) u.set(id);
                }
                IrValue def = LivenessAnalysis.getDef(instr);
                Integer id = def != null ? idMap.get(def) : null;
                if (id != null) d.set(id);
            }
            useBits[bi] = u; defBits[bi] = d;
            liveIn[bi] = (BitSet) u.clone(); liveOut[bi] = new BitSet(n);
        }

        boolean changed = true;
        while (changed) {
            changed = false;
            for (int bi = numBlocks - 1; bi >= 0; bi--) {
                BitSet out = liveOut[bi];
                int oldOut = out.cardinality();
                for (IrBasicBlock succ : cfg.getSuccs(rpo.get(bi))) {
                    Integer si = bbToIdx.get(succ);
                    if (si != null) out.or(liveIn[si]);
                }
                if (out.cardinality() != oldOut) changed = true;
                BitSet nextIn = (BitSet) out.clone();
                nextIn.andNot(defBits[bi]);
                nextIn.or(useBits[bi]);
                if (!nextIn.equals(liveIn[bi])) { liveIn[bi] = nextIn; changed = true; }
            }
        }

        /*
        Part3:构建 BitSet 冲突图、Move 亲和边与跨调用活跃集合
         */
        BitSet[] adj = new BitSet[n];
        for (int i = 0; i < n; i++) adj[i] = new BitSet(n);
        @SuppressWarnings("unchecked")
        List<Integer>[] moveAffinity = new ArrayList[n];
        BitSet crossesCall = new BitSet(n);
        Map<CallInstr, BitSet> liveAcrossCallMap = new HashMap<>();

        BitSet entryLive = (BitSet) liveIn[0].clone();
        for (IrParameter p : params) { Integer pid = idMap.get(p); if (pid != null) entryLive.set(pid); }
        for (IrParameter p : params) { Integer pid = idMap.get(p); if (pid != null) addBitEdges(pid, entryLive, adj); }

        for (int bi = 0; bi < numBlocks; bi++) {
            BitSet live = (BitSet) liveOut[bi].clone();
            List<Instr> instrs = rpo.get(bi).getInstrList();
            for (int i = instrs.size() - 1; i >= 0; i--) {
                Instr instr = instrs.get(i);
                if (folded.contains(instr)) continue;
                if (instr instanceof CallInstr call) {
                    BitSet across = (BitSet) live.clone();
                    Integer callId = idMap.get(call);
                    if (callId != null) across.clear(callId);
                    if (!across.isEmpty()) { liveAcrossCallMap.put(call, across); crossesCall.or(across); }
                }

                IrValue def = LivenessAnalysis.getDef(instr);
                Integer defId = def != null ? idMap.get(def) : null;
                if (defId != null) {
                    if (instr instanceof MoveInstr move) {
                        Integer srcId = idMap.get(move.getSrc());
                        if (srcId != null && !srcId.equals(defId)) {
                            boolean hadSrc = live.get(srcId);
                            live.clear(srcId);
                            addBitEdges(defId, live, adj);
                            if (hadSrc) live.set(srcId);
                            if (moveAffinity[defId] == null) moveAffinity[defId] = new ArrayList<>();
                            if (moveAffinity[srcId] == null) moveAffinity[srcId] = new ArrayList<>();
                            moveAffinity[defId].add(srcId);
                            moveAffinity[srcId].add(defId);
                        } else {
                            addBitEdges(defId, live, adj);
                        }
                    } else {
                        addBitEdges(defId, live, adj);
                    }
                    live.clear(defId);
                }
                for (IrValue u : LivenessAnalysis.getEffectiveUses(instr, folded)) {
                    Integer uid = idMap.get(u);
                    if (uid != null) live.set(uid);
                }
            }
        }

        /*
        Part4:Simplify（低度数队列）与 Select（亲和优先 + 伙伴前瞻 + 跨调用偏好）
         */
        int[] degree = new int[n], selectStack = new int[n];
        boolean[] removed = new boolean[n], inLowQueue = new boolean[n];
        ArrayDeque<Integer> lowQueue = new ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            degree[i] = adj[i].cardinality();
            if (degree[i] < K) { lowQueue.addLast(i); inLowQueue[i] = true; }
        }

        int stackTop = 0;
        for (int rem = n; rem > 0; rem--) {
            int chosen = -1;
            while (!lowQueue.isEmpty()) {
                int cand = lowQueue.pollFirst();
                if (!removed[cand]) { chosen = cand; break; }
            }
            if (chosen == -1) {
                double bestRatio = Double.POSITIVE_INFINITY;
                for (int i = 0; i < n; i++) {
                    if (removed[i]) continue;
                    double ratio = spillCost.getOrDefault(candidates.get(i), 1.0) / Math.max(1, degree[i]);
                    if (ratio < bestRatio) { bestRatio = ratio; chosen = i; }
                }
            }
            removed[chosen] = true;
            selectStack[stackTop++] = chosen;
            for (int nb = adj[chosen].nextSetBit(0); nb >= 0; nb = adj[chosen].nextSetBit(nb + 1)) {
                if (!removed[nb] && --degree[nb] < K && !inLowQueue[nb]) {
                    lowQueue.addLast(nb); inLowQueue[nb] = true;
                }
            }
        }

        Register[] assigned = new Register[n];
        while (stackTop > 0) {
            int u = selectStack[--stackTop];
            Set<Register> forbidden = EnumSet.noneOf(Register.class);
            for (int nb = adj[u].nextSetBit(0); nb >= 0; nb = adj[u].nextSetBit(nb + 1)) {
                if (assigned[nb] != null) forbidden.add(assigned[nb]);
            }

            boolean needCallee = crossesCall.get(u);
            Register picked = null;
            List<Integer> affinities = moveAffinity[u];
            if (affinities != null) {
                for (int partner : affinities) {
                    Register cand = assigned[partner];
                    if (cand != null && !forbidden.contains(cand) && (!needCallee || CALLEE_SAVED_REGS.contains(cand))) {
                        picked = cand; break;
                    }
                }
            }
            if (picked == null) {
                Set<Register> partnerForbidden = EnumSet.noneOf(Register.class);
                if (affinities != null) {
                    for (int partner : affinities) {
                        if (assigned[partner] != null) continue;
                        for (int pNb = adj[partner].nextSetBit(0); pNb >= 0; pNb = adj[partner].nextSetBit(pNb + 1)) {
                            if (assigned[pNb] != null) partnerForbidden.add(assigned[pNb]);
                        }
                    }
                }
                List<Register> firstPool = needCallee ? CALLEE_SAVED_REGS : CALLER_SAVED_REGS;
                List<Register> secondPool = needCallee ? CALLER_SAVED_REGS : CALLEE_SAVED_REGS;
                picked = pickFirstAvailable(firstPool, forbidden, partnerForbidden);
                if (picked == null) picked = pickFirstAvailable(firstPool, forbidden, null);
                if (picked == null) picked = pickFirstAvailable(secondPool, forbidden, partnerForbidden);
                if (picked == null) picked = pickFirstAvailable(secondPool, forbidden, null);
            }
            if (picked != null) { assigned[u] = picked; result.regMap.put(candidates.get(u), picked); }
            else result.spilled.add(candidates.get(u));
        }

        /*
        Part5:汇总被调者保存与各调用点调用者保存寄存器
         */
        Set<Register> usedRegs = EnumSet.noneOf(Register.class);
        usedRegs.addAll(result.regMap.values());
        for (Register r : CALLEE_SAVED_REGS) if (usedRegs.contains(r)) result.usedCalleeSaved.add(r);

        Set<Register> callerSavedSet = EnumSet.copyOf(CALLER_SAVED_REGS);
        for (Map.Entry<CallInstr, BitSet> entry : liveAcrossCallMap.entrySet()) {
            Set<Register> toSave = EnumSet.noneOf(Register.class);
            BitSet across = entry.getValue();
            for (int v = across.nextSetBit(0); v >= 0; v = across.nextSetBit(v + 1)) {
                if (assigned[v] != null && callerSavedSet.contains(assigned[v])) toSave.add(assigned[v]);
            }
            if (!toSave.isEmpty()) result.callerSaveAtCall.put(entry.getKey(), new ArrayList<>(toSave));
        }
        return result;
    }

    private static Register pickFirstAvailable(List<Register> pool, Set<Register> forbidden, Set<Register> avoid) {
        for (Register r : pool) {
            if (!forbidden.contains(r) && (avoid == null || !avoid.contains(r))) return r;
        }
        return null;
    }

    private static void addBitEdges(int u, BitSet live, BitSet[] adj) {
        adj[u].or(live);
        adj[u].clear(u);
        for (int v = live.nextSetBit(0); v >= 0; v = live.nextSetBit(v + 1)) {
            if (v != u) adj[v].set(u);
        }
    }
}
