package optimize.midend;

import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstantChar;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrType;
import midend.llvm.use.IrUse;
import midend.llvm.use.IrUser;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import optimize.analysis.CfgAnalysis;
import optimize.analysis.DomAnalysis;

import java.util.*;

public class Mem2RegPass {
    // 把局部变量的 alloca/load/store 内存读写改造成带 phi 的 SSA 虚拟寄存器数据流
    public static boolean runOnFunction(IrFunction function) {
        List<IrBasicBlock> blocks = function.getBasicBlocks();
        if (blocks.isEmpty())
            return false;

        /*
         * Part1:筛选可提升的标量 alloca
         */
        List<AllocateInstr> promotable = new ArrayList<>();
        for (IrBasicBlock bb : blocks) {
            for (Instr instr : bb.getInstrList()) {
                if (instr instanceof AllocateInstr alloc && isPromotable(alloc))
                    promotable.add(alloc);
            }
        }
        if (promotable.isEmpty())
            return false;

        CfgAnalysis cfg = new CfgAnalysis(function);
        DomAnalysis dom = new DomAnalysis(cfg);
        Map<PhiInstr, AllocateInstr> phiToAlloc = new HashMap<>();
        Set<AllocateInstr> allocSet = new HashSet<>(promotable);

        /*
         * Part2:按迭代支配边界（IDF）在汇合块插入 Phi
         */
        for (AllocateInstr alloc : promotable) {
            Set<IrBasicBlock> defBlocks = new LinkedHashSet<>();
            for (IrUse use : alloc.getUseList()) {
                if (use.getUser() instanceof StoreInstr store && store.getPointer() == alloc) {
                    IrBasicBlock bb = store.getInBasicBlock();
                    if (bb != null && cfg.isReachable(bb))
                        defBlocks.add(bb);
                }
            }
            Set<IrBasicBlock> phiInserted = new HashSet<>();
            ArrayDeque<IrBasicBlock> worklist = new ArrayDeque<>(defBlocks);
            while (!worklist.isEmpty()) {
                IrBasicBlock defBB = worklist.pop();
                for (IrBasicBlock frontier : dom.getDomFrontier(defBB)) {
                    if (phiInserted.add(frontier)) {
                        PhiInstr phi = new PhiInstr(IrBuilder.nextOptVarName(), alloc.getTargetType());
                        frontier.addInstrAtHead(phi);
                        phiToAlloc.put(phi, alloc);
                        if (!defBlocks.contains(frontier))
                            worklist.push(frontier);
                    }
                }
            }
        }

        /*
         * Part3:支配树先序 DFS 重命名并单趟线性删除旧指令
         */
        Map<AllocateInstr, Deque<IrValue>> stacks = new HashMap<>();
        for (AllocateInstr alloc : promotable)
            stacks.put(alloc, new ArrayDeque<>());
        Set<Instr> toErase = new LinkedHashSet<>();
        renameDfs(blocks.get(0), cfg, dom, allocSet, phiToAlloc, stacks, toErase);

        Set<Instr> allDead = new HashSet<>(toErase);
        allDead.addAll(promotable);
        for (IrBasicBlock bb : blocks) {
            ArrayList<Instr> list = bb.getInstrList();
            int writeIdx = 0;
            for (int readIdx = 0; readIdx < list.size(); readIdx++) {
                Instr instr = list.get(readIdx);
                if (allDead.contains(instr)) {
                    instr.clearOperands();
                    instr.setInBasicBlock(null);
                } else {
                    list.set(writeIdx++, instr);
                }
            }
            if (writeIdx < list.size())
                list.subList(writeIdx, list.size()).clear();
        }
        return true;
    }

    private static boolean isPromotable(AllocateInstr alloc) {
        // 筛选可以提升的alloca
        IrType t = alloc.getTargetType();
        if (t != IrBaseType.INT32 && t != IrBaseType.INT8 && t != IrBaseType.INT1)
            return false;
        for (IrUse use : alloc.getUseList()) {
            IrUser user = use.getUser();
            if (user instanceof LoadInstr load) {
                if (load.getPointer() != alloc)
                    return false;
            } else if (user instanceof StoreInstr store) {
                if (store.getPointer() != alloc || store.getValue() == alloc)
                    return false;
            } else {
                return false;
            }
        }
        return true;
    }

    private static void renameDfs(IrBasicBlock bb, CfgAnalysis cfg, DomAnalysis dom, Set<AllocateInstr> allocSet,
            Map<PhiInstr, AllocateInstr> phiToAlloc, Map<AllocateInstr, Deque<IrValue>> stacks,
            Set<Instr> toErase) {
        Map<AllocateInstr, Integer> pushCount = new HashMap<>();

        for (Instr instr : bb.getInstrList()) {
            if (!(instr instanceof PhiInstr phi))
                break;
            AllocateInstr alloc = phiToAlloc.get(phi);
            if (alloc != null) {
                stacks.get(alloc).push(phi);
                pushCount.merge(alloc, 1, Integer::sum);
            }
        }

        for (Instr instr : bb.getInstrList()) {
            if (instr instanceof LoadInstr load && load.getPointer() instanceof AllocateInstr alloc
                    && allocSet.contains(alloc)) {
                load.replaceAllUsesWith(currentTop(alloc, stacks.get(alloc)));
                toErase.add(load);
            } else if (instr instanceof StoreInstr store && store.getPointer() instanceof AllocateInstr alloc
                    && allocSet.contains(alloc)) {
                stacks.get(alloc).push(store.getValue());
                pushCount.merge(alloc, 1, Integer::sum);
                toErase.add(store);
            }
        }

        for (IrBasicBlock succ : cfg.getSuccs(bb)) {
            for (Instr instr : succ.getInstrList()) {
                if (!(instr instanceof PhiInstr phi))
                    break;
                AllocateInstr alloc = phiToAlloc.get(phi);
                if (alloc != null)
                    phi.addIncoming(currentTop(alloc, stacks.get(alloc)), bb);
            }
        }

        for (IrBasicBlock child : dom.getDomChildren(bb)) {
            renameDfs(child, cfg, dom, allocSet, phiToAlloc, stacks, toErase);
        }

        for (Map.Entry<AllocateInstr, Integer> entry : pushCount.entrySet()) {
            Deque<IrValue> stack = stacks.get(entry.getKey());
            for (int i = 0; i < entry.getValue(); i++)
                stack.pop();
        }
    }

    private static IrValue currentTop(AllocateInstr alloc, Deque<IrValue> stack) {
        if (!stack.isEmpty())
            return stack.peek();
        return alloc.getTargetType() == IrBaseType.INT8 ? new IrConstantChar(0) : new IrConstantInt(0);
    }
}
