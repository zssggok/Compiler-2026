package optimize.midend;

import midend.llvm.IrModule;
import midend.llvm.instr.*;
import midend.llvm.instr.io.IoInstr;
import midend.llvm.use.IrUse;
import midend.llvm.use.IrUser;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import optimize.analysis.SideEffectAnalysis;

import java.util.*;

public class DeadCodeElimPass {
    // 激进死代码删除：把毫无影响的指令、只写不读的局部数组、以及永远调用不到的死函数彻底删掉
    public static boolean runOnFunction(IrFunction function, SideEffectAnalysis sideEffect) {
        //死指令消除
        boolean changed = removeWriteOnlyLocalAllocas(function);

       //反向标记活跃变量
        Set<Instr> live = new HashSet<>();
        ArrayDeque<Instr> worklist = new ArrayDeque<>();
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            for (Instr instr : bb.getInstrList()) {
                if (isEssential(instr, sideEffect) && live.add(instr)) worklist.push(instr);
            }
        }
        while (!worklist.isEmpty()) {
            Instr curr = worklist.pop();
            if (curr instanceof PhiInstr phi) {
                for (int i = 0; i < phi.getIncomingCount(); i++) {
                    if (phi.getIncomingValue(i) instanceof Instr def && live.add(def)) worklist.push(def);
                }
            } else {
                for (IrValue op : curr.getUseValueList()) {
                    if (op instanceof Instr def && live.add(def)) worklist.push(def);
                }
            }
        }

        //单趟线性删除
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            ArrayList<Instr> list = bb.getInstrList();
            int writeIdx = 0;
            for (int readIdx = 0; readIdx < list.size(); readIdx++) {
                Instr instr = list.get(readIdx);
                if (live.contains(instr)) {
                    list.set(writeIdx++, instr);
                } else {
                    instr.clearOperands();
                    instr.setInBasicBlock(null);
                    changed = true;
                }
            }
            if (writeIdx < list.size()) list.subList(writeIdx, list.size()).clear();
        }
        return changed;
    }

    private static boolean isEssential(Instr instr, SideEffectAnalysis sideEffect) {
        if (instr.isTerminator() || instr instanceof StoreInstr || instr instanceof IoInstr) return true;
        if (instr instanceof CallInstr call) {
            return sideEffect == null || !sideEffect.canDiscardCall(call.getTargetFunction());
        }
        return false;
    }

    //清理只写不读的局部数组
    private static boolean removeWriteOnlyLocalAllocas(IrFunction function) {
        boolean changed = false;
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            for (Instr instr : new ArrayList<>(bb.getInstrList())) {
                if (!(instr instanceof AllocateInstr alloc)) continue;
                List<StoreInstr> deadStores = new ArrayList<>();
                if (isWriteOnlyAlloc(alloc, deadStores)) {
                    for (StoreInstr st : deadStores) { st.eraseFromParent(); changed = true; }
                }
            }
        }
        return changed;
    }

    private static boolean isWriteOnlyAlloc(AllocateInstr alloc, List<StoreInstr> stores) {
        ArrayDeque<IrValue> worklist = new ArrayDeque<>();
        Set<IrValue> visited = new HashSet<>();
        worklist.push(alloc);
        visited.add(alloc);
        while (!worklist.isEmpty()) {
            IrValue curr = worklist.pop();
            for (IrUse use : curr.getUseList()) {
                IrUser user = use.getUser();
                if (user instanceof GepInstr gep && gep.getPointer() == curr) {
                    if (visited.add(gep)) worklist.push(gep);
                } else if (user instanceof StoreInstr store && store.getPointer() == curr && store.getValue() != curr) {
                    stores.add(store);
                } else {
                    return false;
                }
            }
        }
        return !stores.isEmpty();
    }

    //死函数删除
    public static boolean removeDeadFunctions(IrModule module) {
        IrFunction mainFunc = null;
        for (IrFunction func : module.getFunctions()) {
            if (func.isMainFunction()) { mainFunc = func; break; }
        }
        if (mainFunc == null) return false;

        Set<IrFunction> reachable = new HashSet<>();
        ArrayDeque<IrFunction> worklist = new ArrayDeque<>();
        reachable.add(mainFunc);
        worklist.push(mainFunc);
        while (!worklist.isEmpty()) {
            for (IrBasicBlock bb : worklist.pop().getBasicBlocks()) {
                for (Instr instr : bb.getInstrList()) {
                    if (instr instanceof CallInstr call && reachable.add(call.getTargetFunction())) {
                        worklist.push(call.getTargetFunction());
                    }
                }
            }
        }

        List<IrFunction> deadFuncs = new ArrayList<>();
        for (IrFunction f : module.getFunctions()) {
            if (!reachable.contains(f)) deadFuncs.add(f);
        }
        if (deadFuncs.isEmpty()) return false;
        for (IrFunction dead : deadFuncs) {
            for (IrBasicBlock bb : new ArrayList<>(dead.getBasicBlocks())) dead.removeBasicBlock(bb);
        }
        module.getFunctions().removeAll(deadFuncs);
        return true;
    }
}
