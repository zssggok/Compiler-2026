package optimize.midend;

import midend.llvm.IrBuilder;
import midend.llvm.instr.*;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import optimize.analysis.CfgAnalysis;
import optimize.analysis.LivenessAnalysis;

import java.util.*;

//退出 SSA（Phi 消除）
public class PhiElimPass {

    private static class CopyPair {
        final IrValue dst;
        IrValue src;

        CopyPair(IrValue dst, IrValue src) {
            this.dst = dst;
            this.src = src;
        }
    }

    public static void runOnFunction(IrFunction function) {
        if (function.getBasicBlocks().isEmpty())
            return;
        CfgAnalysis cfg = new CfgAnalysis(function);
        // 超大函数直接拆边，避免全局 SSA 活跃计算 O(B*V) 超时
        Map<IrBasicBlock, Set<IrValue>> ssaLiveIn = function.getBasicBlocks().size() <= 1024 ? computeSsaLiveIn(cfg)
                : null;

        Map<IrBasicBlock, List<CopyPair>> blockCopies = new LinkedHashMap<>();
        List<PhiInstr> allPhis = new ArrayList<>();

        /*
         * Part1:收集各边并行拷贝并决定放置块
         */
        for (IrBasicBlock bb : new ArrayList<>(function.getBasicBlocks())) {
            List<PhiInstr> phis = new ArrayList<>();
            for (Instr instr : bb.getInstrList()) {
                if (instr instanceof PhiInstr phi)
                    phis.add(phi);
                else
                    break;
            }
            if (phis.isEmpty())
                continue;
            allPhis.addAll(phis);

            Map<IrBasicBlock, List<CopyPair>> predToPairs = new LinkedHashMap<>();
            for (PhiInstr phi : phis) {
                for (int i = 0; i < phi.getIncomingCount(); i++) {
                    IrValue src = phi.getIncomingValue(i);
                    if (src != phi) {
                        predToPairs.computeIfAbsent(phi.getIncomingBlock(i), k -> new ArrayList<>())
                                .add(new CopyPair(phi, src));
                    }
                }
            }

            for (Map.Entry<IrBasicBlock, List<CopyPair>> entry : predToPairs.entrySet()) {
                IrBasicBlock pred = entry.getKey();
                List<CopyPair> pairs = entry.getValue();
                if (pairs.isEmpty())
                    continue;

                IrBasicBlock placeBlock;
                if (cfg.getSuccs(pred).size() > 1
                        && !(ssaLiveIn != null && canPlaceCopiesInPred(pred, bb, pairs, cfg, ssaLiveIn))) {
                    placeBlock = new IrBasicBlock(IrBuilder.nextOptBlockName("phi_split"), function);
                    function.addBasicBlockBefore(bb, placeBlock);
                    CfgAnalysis.redirectTerminator(pred, bb, placeBlock);
                    placeBlock.addInstr(new JumpInstr(bb));
                } else {
                    placeBlock = pred;
                }
                blockCopies.computeIfAbsent(placeBlock, k -> new ArrayList<>()).addAll(pairs);
            }
        }

        /*
         * Part2:串行化并行拷贝并摘除原 Phi
         */
        for (Map.Entry<IrBasicBlock, List<CopyPair>> entry : blockCopies.entrySet()) {
            for (MoveInstr mv : serializeParallelCopies(entry.getValue())) {
                entry.getKey().addInstrBeforeTerminator(mv);
            }
        }
        for (PhiInstr phi : allPhis) {
            if (phi.getInBasicBlock() != null)
                phi.getInBasicBlock().removeInstr(phi);
        }
    }

    private static boolean canPlaceCopiesInPred(IrBasicBlock pred, IrBasicBlock targetBB, List<CopyPair> pairs,
            CfgAnalysis cfg, Map<IrBasicBlock, Set<IrValue>> ssaLiveIn) {
        Set<IrValue> termOps = new HashSet<>();
        if (pred.getTerminator() instanceof BranchInstr br) {
            termOps.add(br.getCondition());
            if (br.getCondition() instanceof CompareInstr cmp && cmp.getInBasicBlock() == pred) {
                termOps.add(cmp.getValueL());
                termOps.add(cmp.getValueR());
            }
        }

        Set<IrValue> liveOnOtherEdges = new HashSet<>();
        for (IrBasicBlock other : cfg.getSuccs(pred)) {
            if (other == targetBB)
                continue;
            liveOnOtherEdges.addAll(ssaLiveIn.getOrDefault(other, Collections.emptySet()));
            for (Instr instr : other.getInstrList()) {
                if (!(instr instanceof PhiInstr phi))
                    break;
                IrValue inc = phi.getIncomingValueForBlock(pred);
                if (inc != null)
                    liveOnOtherEdges.add(inc);
            }
        }

        for (CopyPair pair : pairs) {
            if (liveOnOtherEdges.contains(pair.dst) || termOps.contains(pair.dst))
                return false;
        }
        return true;
    }

    private static Map<IrBasicBlock, Set<IrValue>> computeSsaLiveIn(CfgAnalysis cfg) {
        List<IrBasicBlock> rpo = cfg.getRpoBlocks();
        Map<IrBasicBlock, Set<IrValue>> liveIn = new HashMap<>(), liveOut = new HashMap<>(), defMap = new HashMap<>();

        for (IrBasicBlock bb : rpo) {
            Set<IrValue> use = new HashSet<>(), def = new HashSet<>();
            for (Instr instr : bb.getInstrList()) {
                if (instr instanceof PhiInstr phi) {
                    def.add(phi);
                } else {
                    for (IrValue u : LivenessAnalysis.getUses(instr)) {
                        if (!def.contains(u))
                            use.add(u);
                    }
                    IrValue d = LivenessAnalysis.getDef(instr);
                    if (d != null)
                        def.add(d);
                }
            }
            defMap.put(bb, def);
            liveIn.put(bb, use);
            liveOut.put(bb, new HashSet<>());
        }

        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = rpo.size() - 1; i >= 0; i--) {
                IrBasicBlock bb = rpo.get(i);
                Set<IrValue> out = liveOut.get(bb);
                int oldOut = out.size();
                for (IrBasicBlock succ : cfg.getSuccs(bb)) {
                    Set<IrValue> succIn = liveIn.get(succ);
                    if (succIn != null)
                        out.addAll(succIn);
                    for (Instr instr : succ.getInstrList()) {
                        if (!(instr instanceof PhiInstr phi))
                            break;
                        IrValue inc = phi.getIncomingValueForBlock(bb);
                        if (LivenessAnalysis.isVirtualReg(inc))
                            out.add(inc);
                    }
                }
                if (out.size() != oldOut)
                    changed = true;

                Set<IrValue> in = liveIn.get(bb), def = defMap.get(bb);
                int oldIn = in.size();
                for (IrValue v : out) {
                    if (!def.contains(v))
                        in.add(v);
                }
                if (in.size() != oldIn)
                    changed = true;
            }
        }
        return liveIn;
    }

    private static List<MoveInstr> serializeParallelCopies(List<CopyPair> rawPairs) {
        List<CopyPair> pending = new ArrayList<>();
        for (CopyPair p : rawPairs) {
            if (p.dst != p.src)
                pending.add(new CopyPair(p.dst, p.src));
        }
        List<MoveInstr> result = new ArrayList<>();
        while (!pending.isEmpty()) {
            Set<IrValue> liveSrcs = new HashSet<>();
            for (CopyPair p : pending)
                liveSrcs.add(p.src);

            int readyIdx = -1;
            for (int i = 0; i < pending.size(); i++) {
                if (!liveSrcs.contains(pending.get(i).dst)) {
                    readyIdx = i;
                    break;
                }
            }
            if (readyIdx >= 0) {
                CopyPair ready = pending.remove(readyIdx);
                result.add(new MoveInstr(ready.dst, ready.src));
            } else {
                // 用临时寄存器打破交换环
                CopyPair cycleBreak = pending.get(0);
                PhiInstr tempReg = new PhiInstr(IrBuilder.nextOptVarName(), cycleBreak.src.getIrType());
                IrValue savedSrc = cycleBreak.src;
                result.add(new MoveInstr(tempReg, savedSrc));
                for (CopyPair p : pending) {
                    if (p.src == savedSrc)
                        p.src = tempReg;
                }
            }
        }
        return result;
    }
}
