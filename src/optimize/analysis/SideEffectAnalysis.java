package optimize.analysis;

import midend.llvm.IrModule;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.instr.io.GetStringInstr;
import midend.llvm.instr.io.IoInstr;
import midend.llvm.type.IrPointerType;
import midend.llvm.value.*;

import java.util.*;

//过程间副作用分析与基础别名分析
public class SideEffectAnalysis {

    public static class FuncSummary {
        public boolean doesIo = false;
        public boolean writesPtrParam = false;
        public boolean readsPtrParam = false;
        public boolean writesUnknown = false;
        public boolean readsUnknown = false;
        public final Set<IrGlobalValue> writtenGlobals = new HashSet<>();
        public final Set<IrGlobalValue> readGlobals = new HashSet<>();

        public boolean isReadOnly() { return !doesIo && !writesPtrParam && !writesUnknown && writtenGlobals.isEmpty(); }
        public boolean isStrictlyPure() { return isReadOnly() && !readsPtrParam && !readsUnknown && readGlobals.isEmpty(); }
        public boolean isPureModuloGlobals() { return isReadOnly() && !readsPtrParam && !readsUnknown; }
    }

    private final Map<IrFunction, FuncSummary> summaries = new HashMap<>();
    private final Set<AllocateInstr> escapedAllocas = new HashSet<>();
    private Set<IrFunction> removableCalls;

    public SideEffectAnalysis(IrModule module) { analyze(module); }

    private void analyze(IrModule module) {
        /*
        Part1:扫描各函数直接的 IO、访存和局部 alloca 逃逸
         */
        for (IrFunction func : module.getFunctions()) {
            FuncSummary sum = new FuncSummary();
            summaries.put(func, sum);
            for (IrBasicBlock bb : func.getBasicBlocks()) {
                for (Instr instr : bb.getInstrList()) {
                    if (instr instanceof IoInstr) {
                        sum.doesIo = true;
                        if (instr instanceof GetStringInstr readString) {
                            recordMemAccess(sum, getBaseObject(readString.getBuffer()), true);
                        }
                    } else if (instr instanceof StoreInstr store) {
                        recordMemAccess(sum, getBaseObject(store.getPointer()), true);
                        if (getBaseObject(store.getValue()) instanceof AllocateInstr alloc) escapedAllocas.add(alloc);
                    } else if (instr instanceof LoadInstr load) {
                        recordMemAccess(sum, getBaseObject(load.getPointer()), false);
                    } else if (instr instanceof CallInstr call) {
                        for (IrValue arg : call.getParamList()) {
                            if (getBaseObject(arg) instanceof AllocateInstr alloc) escapedAllocas.add(alloc);
                        }
                    }
                }
            }
        }

        /*
        Part2:在调用图上不动点传播副作用
         */
        boolean changed = true;
        while (changed) {
            changed = false;
            for (IrFunction func : module.getFunctions()) {
                FuncSummary callerSum = summaries.get(func);
                for (IrBasicBlock bb : func.getBasicBlocks()) {
                    for (Instr instr : bb.getInstrList()) {
                        if (!(instr instanceof CallInstr call)) continue;
                        FuncSummary calleeSum = summaries.get(call.getTargetFunction());
                        if (calleeSum == null) continue;

                        if (calleeSum.doesIo && !callerSum.doesIo) { callerSum.doesIo = true; changed = true; }
                        if (calleeSum.writesUnknown && !callerSum.writesUnknown) { callerSum.writesUnknown = true; changed = true; }
                        if (calleeSum.readsUnknown && !callerSum.readsUnknown) { callerSum.readsUnknown = true; changed = true; }
                        if (callerSum.writtenGlobals.addAll(calleeSum.writtenGlobals)) changed = true;
                        if (callerSum.readGlobals.addAll(calleeSum.readGlobals)) changed = true;

                        if (calleeSum.writesPtrParam || calleeSum.readsPtrParam) {
                            for (IrValue arg : call.getParamList()) {
                                IrValue base = getBaseObject(arg);
                                if (base instanceof IrGlobalValue gv) {
                                    if (calleeSum.writesPtrParam && callerSum.writtenGlobals.add(gv)) changed = true;
                                    if (calleeSum.readsPtrParam && callerSum.readGlobals.add(gv)) changed = true;
                                } else if (base instanceof IrParameter) {
                                    if (calleeSum.writesPtrParam && !callerSum.writesPtrParam) { callerSum.writesPtrParam = true; changed = true; }
                                    if (calleeSum.readsPtrParam && !callerSum.readsPtrParam) { callerSum.readsPtrParam = true; changed = true; }
                                } else if (!(base instanceof AllocateInstr) && arg.getIrType() instanceof IrPointerType) {
                                    if (calleeSum.writesPtrParam && !callerSum.writesUnknown) { callerSum.writesUnknown = true; changed = true; }
                                    if (calleeSum.readsPtrParam && !callerSum.readsUnknown) { callerSum.readsUnknown = true; changed = true; }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private void recordMemAccess(FuncSummary sum, IrValue base, boolean isWrite) {
        if (base instanceof IrGlobalValue gv) {
            if (isWrite) sum.writtenGlobals.add(gv);
            else sum.readGlobals.add(gv);
        } else if (base instanceof IrParameter) {
            if (isWrite) sum.writesPtrParam = true;
            else sum.readsPtrParam = true;
        } else if (!(base instanceof AllocateInstr)) {
            if (isWrite) sum.writesUnknown = true;
            else sum.readsUnknown = true;
        }
    }

    public FuncSummary getSummary(IrFunction func) { return summaries.getOrDefault(func, new FuncSummary()); }
    public boolean isStrictlyPure(IrFunction func) { return getSummary(func).isStrictlyPure(); }
    public boolean isReadOnly(IrFunction func) { return getSummary(func).isReadOnly(); }

    public boolean canDiscardCall(IrFunction function) {
        FuncSummary summary = summaries.get(function);
        if (summary == null || !summary.isReadOnly()) return false;
        if (removableCalls == null) removableCalls = findReturningReadOnlyFunctions();
        return removableCalls.contains(function);
    }

    private Set<IrFunction> findReturningReadOnlyFunctions() {
        Map<IrFunction, Integer> unresolved = new HashMap<>();
        Map<IrFunction, List<IrFunction>> callers = new HashMap<>();
        Deque<IrFunction> ready = new ArrayDeque<>();
        for (IrFunction function : summaries.keySet()) {
            if (!isReadOnly(function)) continue;
            Set<IrFunction> callees = collectCalleesOfAcyclicFunction(function);
            if (callees == null) continue;
            unresolved.put(function, callees.size());
            for (IrFunction callee : callees) {
                callers.computeIfAbsent(callee, key -> new ArrayList<>()).add(function);
            }
            if (callees.isEmpty()) ready.addLast(function);
        }

        Set<IrFunction> proven = new HashSet<>();
        // Recursion and calls to unproven functions leave unresolved dependencies.
        while (!ready.isEmpty()) {
            IrFunction function = ready.removeFirst();
            proven.add(function);
            for (IrFunction caller : callers.getOrDefault(function, List.of())) {
                if (unresolved.merge(caller, -1, Integer::sum) == 0) ready.addLast(caller);
            }
        }
        return proven;
    }

    private static Set<IrFunction> collectCalleesOfAcyclicFunction(IrFunction function) {
        if (function.getBasicBlocks().isEmpty() || function.getBasicBlocks().size() > 2048) return null;
        CfgAnalysis cfg = new CfgAnalysis(function);
        Set<IrBasicBlock> visited = new HashSet<>();
        Set<IrFunction> callees = new HashSet<>();
        for (IrBasicBlock block : cfg.getRpoBlocks()) {
            List<IrBasicBlock> successors = cfg.getSuccs(block);
            Instr terminator = block.getTerminator();
            if (successors.isEmpty() && !(terminator instanceof ReturnInstr)) return null;
            if (terminator instanceof BranchInstr branch && successors.size() == 1
                    && branch.getTrueBlock() != branch.getFalseBlock()) return null;

            // Reverse postorder is topological exactly when all edges go forward.
            visited.add(block);
            for (IrBasicBlock successor : successors) {
                if (visited.contains(successor)) return null;
            }
            for (Instr instr : block.getInstrList()) {
                if (instr instanceof CallInstr call) callees.add(call.getTargetFunction());
            }
        }
        return callees;
    }

    /*
    Part3:指针基址追溯与别名判定
     */
    public static IrValue getBaseObject(IrValue ptr) {
        IrValue curr = ptr;
        Set<IrValue> visited = new HashSet<>();
        while (curr instanceof GepInstr gep && visited.add(curr)) curr = gep.getPointer();
        return curr;
    }

    public static Integer getConstElementOffset(IrValue ptr) {
        int total = 0;
        IrValue curr = ptr;
        Set<IrValue> visited = new HashSet<>();
        while (curr instanceof GepInstr gep && visited.add(curr)) {
            if (gep.getOffset() instanceof IrConstantInt ci) {
                total += ci.getValue();
                curr = gep.getPointer();
            } else {
                return null;
            }
        }
        return total;
    }

    public boolean mayAlias(IrValue p1, IrValue p2) {
        if (p1 == p2) return true;
        IrValue base1 = getBaseObject(p1), base2 = getBaseObject(p2);

        if (base1 == base2) {
            Integer off1 = getConstElementOffset(p1), off2 = getConstElementOffset(p2);
            if (off1 != null && off2 != null && !off1.equals(off2)) return false;
            if (p1 instanceof GepInstr g1 && p2 instanceof GepInstr g2 && g1.getPointer() == g2.getPointer()
                    && areDefinitelyDifferent(g1.getOffset(), g2.getOffset())) {
                return false;
            }
            return true;
        }
        if (base1 instanceof IrGlobalValue && base2 instanceof IrGlobalValue) return false;
        if (base1 instanceof AllocateInstr && base2 instanceof AllocateInstr) return false;
        if ((base1 instanceof AllocateInstr && base2 instanceof IrGlobalValue)
                || (base2 instanceof AllocateInstr && base1 instanceof IrGlobalValue)) return false;
        if (base1 instanceof AllocateInstr a1 && !escapedAllocas.contains(a1) && base2 instanceof IrParameter) return false;
        if (base2 instanceof AllocateInstr a2 && !escapedAllocas.contains(a2) && base1 instanceof IrParameter) return false;
        return true;
    }

    public static boolean mustAlias(IrValue p1, IrValue p2) {
        if (p1 == p2) return true;
        if (getBaseObject(p1) != getBaseObject(p2)) return false;
        Integer off1 = getConstElementOffset(p1), off2 = getConstElementOffset(p2);
        if (off1 != null && off2 != null) return off1.equals(off2);
        if (p1 instanceof GepInstr g1 && p2 instanceof GepInstr g2) {
            return mustAlias(g1.getPointer(), g2.getPointer()) && g1.getOffset() == g2.getOffset();
        }
        return false;
    }

    public boolean callMayWrite(CallInstr call, IrValue ptr) {
        FuncSummary sum = getSummary(call.getTargetFunction());
        if (sum.isReadOnly()) return false;
        if (sum.writesUnknown) return true;
        IrValue base = getBaseObject(ptr);
        if (base instanceof AllocateInstr alloc && !escapedAllocas.contains(alloc)) return false;
        if (base instanceof IrGlobalValue gv) {
            if (sum.writtenGlobals.contains(gv)) return true;
            if (sum.writesPtrParam) {
                for (IrValue arg : call.getParamList()) {
                    // The callee can write any element reachable through its array parameter.
                    if (arg.getIrType() instanceof IrPointerType
                            && mayAlias(getBaseObject(arg), base)) return true;
                }
            }
            return false;
        }
        if (base instanceof IrParameter) return sum.writesPtrParam || !sum.writtenGlobals.isEmpty();
        return true;
    }

    private static boolean areDefinitelyDifferent(IrValue a, IrValue b) {
        if (a instanceof IrConstantInt ca && b instanceof IrConstantInt cb) return ca.getValue() != cb.getValue();
        return isShiftByNonZeroConst(a, b) || isShiftByNonZeroConst(b, a);
    }

    private static boolean isShiftByNonZeroConst(IrValue expr, IrValue base) {
        if (!(expr instanceof AluInstr alu)) return false;
        AluInstr.AluType op = alu.getAluOp();
        if (op != AluInstr.AluType.ADD && op != AluInstr.AluType.SUB) return false;
        if (alu.getValueL() == base && alu.getValueR() instanceof IrConstantInt c && c.getValue() != 0) return true;
        return op == AluInstr.AluType.ADD && alu.getValueR() == base
                && alu.getValueL() instanceof IrConstantInt c && c.getValue() != 0;
    }
}
