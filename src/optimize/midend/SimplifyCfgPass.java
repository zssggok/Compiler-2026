package optimize.midend;

import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import optimize.analysis.CfgAnalysis;

import java.util.*;

//控制流图化简：清理死代码，多余跳转，不可达块和分支化简等
public class SimplifyCfgPass {

    public static void pruneAfterRewrite(IrFunction function) {
        trimAfterTerminator(function);
        removeUnreachableBlocks(function);
    }

    public static boolean runOnFunction(IrFunction function) {
        boolean anyChanged = false, changed = true;
        while (changed) {
            changed = trimAfterTerminator(function)
                    | simplifyBranches(function)
                    | removeUnreachableBlocks(function)
                    | simplifyTrivialPhis(function)
                    | mergeLinearBlocks(function)
                    | eliminateTrampolineBlocks(function);
            anyChanged |= changed;
        }
        return anyChanged;
    }

    private static boolean trimAfterTerminator(IrFunction function) {
        boolean changed = false;
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            ArrayList<Instr> list = bb.getInstrList();
            int termIdx = -1;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).isTerminator()) {
                    termIdx = i;
                    break;
                }
            }
            if (termIdx >= 0 && termIdx < list.size() - 1) {
                while (list.size() - 1 > termIdx)
                    bb.removeInstr(list.get(list.size() - 1));
                changed = true;
            }
        }
        return changed;
    }

    private static boolean simplifyBranches(IrFunction function) {
        boolean changed = false;
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            if (!(bb.getTerminator() instanceof BranchInstr br))
                continue;
            IrBasicBlock target = null, removed = null;
            if (br.getTrueBlock() == br.getFalseBlock()) {
                target = br.getTrueBlock();
            } else if (br.getCondition() instanceof IrConstantInt ci) {
                target = ci.getValue() != 0 ? br.getTrueBlock() : br.getFalseBlock();
                removed = ci.getValue() != 0 ? br.getFalseBlock() : br.getTrueBlock();
            }
            if (target != null) {
                bb.removeInstr(br);
                bb.addInstr(new JumpInstr(target));
                if (removed != null && removed != target)
                    removeBlockFromPhis(removed, bb);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean removeUnreachableBlocks(IrFunction function) {
        CfgAnalysis cfg = new CfgAnalysis(function);
        List<IrBasicBlock> toRemove = new ArrayList<>();
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            if (!cfg.isReachable(bb))
                toRemove.add(bb);
        }
        if (toRemove.isEmpty())
            return false;

        Set<IrBasicBlock> removedSet = new HashSet<>(toRemove);
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            if (removedSet.contains(bb))
                continue;
            for (Instr instr : bb.getInstrList()) {
                if (!(instr instanceof PhiInstr phi))
                    break;
                for (IrBasicBlock deadPred : toRemove)
                    phi.removeIncomingBlock(deadPred);
            }
        }
        for (IrBasicBlock dead : toRemove) {
            for (Instr instr : dead.getInstrList()) {
                instr.clearOperands();
                instr.setInBasicBlock(null);
            }
            dead.getInstrList().clear();
        }
        function.getBasicBlocks().removeIf(removedSet::contains);
        return true;
    }

    public static boolean simplifyTrivialPhis(IrFunction function) {
        boolean changed = false;
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            for (Instr instr : new ArrayList<>(bb.getInstrList())) {
                if (!(instr instanceof PhiInstr phi))
                    break;
                IrValue repl = getTrivialPhiReplacement(phi);
                if (repl != null) {
                    phi.replaceAllUsesWith(repl);
                    bb.removeInstr(phi);
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static IrValue getTrivialPhiReplacement(PhiInstr phi) {
        int count = phi.getIncomingCount();
        if (count == 0)
            return null;
        IrValue unique = null;
        for (int i = 0; i < count; i++) {
            IrValue val = phi.getIncomingValue(i);
            if (val == phi)
                continue;
            if (unique == null)
                unique = val;
            else if (unique != val)
                return null;
        }
        return unique;
    }

    // 批量线性合并（避免单次合并重建 CFG 导致的 O(B^2) 超时）
    private static boolean mergeLinearBlocks(IrFunction function) {
        CfgAnalysis cfg = new CfgAnalysis(function);
        List<IrBasicBlock> blocks = function.getBasicBlocks();
        if (blocks.size() <= 1)
            return false;
        IrBasicBlock entry = blocks.get(0);

        boolean anyMerged = false;
        Set<IrBasicBlock> removed = new HashSet<>();
        for (IrBasicBlock a : new ArrayList<>(blocks)) {
            if (removed.contains(a) || !cfg.isReachable(a))
                continue;
            while (a.getTerminator() instanceof JumpInstr jump) {
                IrBasicBlock b = jump.getTargetBlock();
                if (b == a || b == entry || removed.contains(b))
                    break;
                List<IrBasicBlock> bPreds = cfg.getPreds(b);
                if (bPreds.size() != 1 || bPreds.get(0) != a)
                    break;

                for (Instr instr : new ArrayList<>(b.getInstrList())) {
                    if (!(instr instanceof PhiInstr phi))
                        break;
                    IrValue val = phi.getIncomingValueForBlock(a);
                    if (val != null)
                        phi.replaceAllUsesWith(val);
                    b.removeInstr(phi);
                }
                a.removeInstr(jump);
                for (Instr instr : b.getInstrList()) {
                    instr.setInBasicBlock(a);
                    a.getInstrList().add(instr);
                }
                b.getInstrList().clear();

                for (IrBasicBlock succ : cfg.getSuccs(b)) {
                    for (Instr instr : succ.getInstrList()) {
                        if (!(instr instanceof PhiInstr phi))
                            break;
                        phi.replaceIncomingBlock(b, a);
                    }
                    List<IrBasicBlock> succPreds = cfg.getPreds(succ);
                    for (int i = 0; i < succPreds.size(); i++) {
                        if (succPreds.get(i) == b)
                            succPreds.set(i, a);
                    }
                }
                removed.add(b);
                anyMerged = true;
            }
        }
        if (anyMerged)
            function.getBasicBlocks().removeIf(removed::contains);
        return anyMerged;
    }

    // 消除仅含一条 JumpInstr 的空跳板基本块
    private static boolean eliminateTrampolineBlocks(IrFunction function) {
        CfgAnalysis cfg = new CfgAnalysis(function);
        List<IrBasicBlock> blocks = function.getBasicBlocks();
        if (blocks.size() <= 1 || blocks.size() > 2048)
            return false;
        IrBasicBlock entry = blocks.get(0);

        for (IrBasicBlock b : new ArrayList<>(blocks)) {
            if (b == entry || b.getInstrList().size() != 1)
                continue;
            if (!(b.getInstrList().get(0) instanceof JumpInstr jump))
                continue;
            IrBasicBlock target = jump.getTargetBlock();
            if (target == b)
                continue;
            List<IrBasicBlock> bPreds = cfg.getPreds(b);
            if (bPreds.isEmpty())
                continue;

            boolean targetHasPhi = !target.getInstrList().isEmpty() && target.getInstrList().get(0) instanceof PhiInstr;
            if (targetHasPhi && hasPhiConflict(target, b, bPreds, new HashSet<>(cfg.getPreds(target))))
                continue;

            if (targetHasPhi) {
                for (Instr instr : target.getInstrList()) {
                    if (!(instr instanceof PhiInstr phi))
                        break;
                    IrValue valFromB = phi.getIncomingValueForBlock(b);
                    phi.removeIncomingBlock(b);
                    if (valFromB != null) {
                        for (IrBasicBlock p : bPreds) {
                            if (phi.getIncomingValueForBlock(p) == null)
                                phi.addIncoming(valFromB, p);
                        }
                    }
                }
            }
            for (IrBasicBlock p : bPreds)
                CfgAnalysis.redirectTerminator(p, b, target);
            function.removeBasicBlock(b);
            return true;
        }
        return false;
    }

    private static boolean hasPhiConflict(IrBasicBlock target, IrBasicBlock b, List<IrBasicBlock> bPreds,
            Set<IrBasicBlock> targetPreds) {
        for (IrBasicBlock p : bPreds) {
            if (!targetPreds.contains(p))
                continue;
            for (Instr instr : target.getInstrList()) {
                if (!(instr instanceof PhiInstr phi))
                    break;
                if (phi.getIncomingValueForBlock(p) != phi.getIncomingValueForBlock(b))
                    return true;
            }
        }
        return false;
    }

    private static void removeBlockFromPhis(IrBasicBlock target, IrBasicBlock removedPred) {
        for (Instr instr : target.getInstrList()) {
            if (!(instr instanceof PhiInstr phi))
                break;
            phi.removeIncomingBlock(removedPred);
        }
    }
}
