package optimize.midend;

import midend.llvm.IrBuilder;
import midend.llvm.IrModule;
import midend.llvm.instr.*;
import midend.llvm.instr.io.IoInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrParameter;
import midend.llvm.value.IrValue;
import optimize.OptUtil;
import optimize.analysis.LoopAnalysis;

import java.util.*;

//函数内联（含普通非递归内联与极小型单自递归函数的 2 轮受控自展开）
public class FunctionInlinePass {

    private static final int MAX_CALLEE_SIZE_NORMAL = 85;
    private static final int MAX_CALLEE_SIZE_IN_LOOP = 160;
    private static final int MAX_CALLEE_SIZE_SINGLE_CALL = 260;
    private static final int MAX_CALLER_SIZE = 1400;

    public static boolean run(IrModule module) {
        boolean anyChanged = false;

        /*
        Part1:多轮非递归函数内联（最多 6 轮）
         */
        for (int round = 0; round < 6; round++) {
            Map<IrFunction, Set<IrFunction>> callGraph = buildCallGraph(module);
            Set<IrFunction> recursiveFuncs = findRecursiveFunctions(module, callGraph);
            Map<IrFunction, Integer> callSiteCounts = countCallSites(module);
            Map<IrFunction, Integer> funcSizes = computeFuncSizes(module);

            boolean roundChanged = false;
            for (IrFunction caller : new ArrayList<>(module.getFunctions())) {
                int callerSize = funcSizes.getOrDefault(caller, 0);
                if (callerSize >= MAX_CALLER_SIZE) continue;

                LoopAnalysis loopAnalysis = new LoopAnalysis(caller);
                List<CallInstr> candidates = new ArrayList<>();
                for (IrBasicBlock bb : caller.getBasicBlocks()) {
                    int depth = loopAnalysis.getLoopDepth(bb);
                    for (Instr instr : bb.getInstrList()) {
                        if (instr instanceof CallInstr call && shouldInline(caller, call.getTargetFunction(),
                                depth, recursiveFuncs, callSiteCounts, funcSizes, callerSize)) {
                            candidates.add(call);
                        }
                    }
                }
                for (CallInstr call : candidates) {
                    if (call.getInBasicBlock() == null) continue;
                    IrFunction callee = call.getTargetFunction();
                    int calleeSize = countInstructions(callee);
                    if (callerSize + calleeSize > MAX_CALLER_SIZE) continue;
                    inlineCallSite(caller, call, callee);
                    callerSize += calleeSize;
                    roundChanged = true;
                    anyChanged = true;
                }
            }
            if (!roundChanged) break;
        }

        /*
        Part2:极小型单自递归函数 2 轮受控自展开（等效 4x 展开，大幅削减递归栈帧开销）
         */
        anyChanged |= unrollTinySelfRecursiveFunctions(module);
        return anyChanged;
    }

    private static boolean unrollTinySelfRecursiveFunctions(IrModule module) {
        boolean anyChanged = false;
        for (IrFunction func : module.getFunctions()) {
            if (func.isMainFunction() || func.getBasicBlocks().isEmpty() || countInstructions(func) > 32) continue;

            int selfCalls = 0;
            boolean eligible = true;
            for (IrBasicBlock bb : func.getBasicBlocks()) {
                for (Instr instr : bb.getInstrList()) {
                    if (instr instanceof AllocateInstr || instr instanceof IoInstr) { eligible = false; break; }
                    if (instr instanceof CallInstr call && call.getTargetFunction() == func) selfCalls++;
                }
                if (!eligible) break;
            }
            if (!eligible || selfCalls != 1) continue;

            for (int round = 0; round < 2; round++) {
                CallInstr targetCall = null;
                int callCount = 0;
                for (IrBasicBlock bb : func.getBasicBlocks()) {
                    for (Instr instr : bb.getInstrList()) {
                        if (instr instanceof CallInstr call && call.getTargetFunction() == func) {
                            targetCall = call;
                            callCount++;
                        }
                    }
                }
                if (callCount == 1 && targetCall != null && countInstructions(func) <= 70) {
                    inlineCallSite(func, targetCall, func);
                    SimplifyCfgPass.runOnFunction(func);
                    anyChanged = true;
                } else {
                    break;
                }
            }
        }
        return anyChanged;
    }

    private static boolean shouldInline(IrFunction caller, IrFunction callee, int loopDepth,
                                        Set<IrFunction> recursiveFuncs, Map<IrFunction, Integer> callSiteCounts,
                                        Map<IrFunction, Integer> funcSizes, int callerSize) {
        if (callee == caller || callee.isMainFunction() || recursiveFuncs.contains(callee)
                || callee.getBasicBlocks().isEmpty()) return false;
        int calleeSize = funcSizes.getOrDefault(callee, 0);
        if (callerSize + calleeSize > MAX_CALLER_SIZE) return false;
        if (callSiteCounts.getOrDefault(callee, 0) == 1 && calleeSize <= MAX_CALLEE_SIZE_SINGLE_CALL) return true;
        if (loopDepth > 0 && calleeSize <= MAX_CALLEE_SIZE_IN_LOOP) return true;
        return calleeSize <= MAX_CALLEE_SIZE_NORMAL;
    }

    /*
    Part3:单个调用点 IR 级内联替换（兼容 caller == callee 的自内联）
     */
    private static void inlineCallSite(IrFunction caller, CallInstr call, IrFunction callee) {
        IrBasicBlock callBlock = call.getInBasicBlock();
        int callIdx = callBlock.getInstrList().indexOf(call);
        if (callIdx < 0) return;

        //先对 callee 基本块、指令和 Phi 来路拍快照，防止自内联拆块时污染克隆源
        List<IrBasicBlock> calleeBlocks = new ArrayList<>(callee.getBasicBlocks());
        List<List<Instr>> calleeInstrSnapshots = new ArrayList<>(calleeBlocks.size());
        Map<PhiInstr, List<IrValue>> phiValSnaps = new HashMap<>();
        Map<PhiInstr, List<IrBasicBlock>> phiBlkSnaps = new HashMap<>();
        for (IrBasicBlock oldBB : calleeBlocks) {
            List<Instr> snap = new ArrayList<>(oldBB.getInstrList());
            calleeInstrSnapshots.add(snap);
            for (Instr instr : snap) {
                if (!(instr instanceof PhiInstr phi)) break;
                int cnt = phi.getIncomingCount();
                List<IrValue> vs = new ArrayList<>(cnt);
                List<IrBasicBlock> bs = new ArrayList<>(cnt);
                for (int k = 0; k < cnt; k++) { vs.add(phi.getIncomingValue(k)); bs.add(phi.getIncomingBlock(k)); }
                phiValSnaps.put(phi, vs);
                phiBlkSnaps.put(phi, bs);
            }
        }

        //1. 拆分 callBlock 为 callBlock + afterBlock，并更新原后继 Phi
        IrBasicBlock afterBlock = new IrBasicBlock(IrBuilder.nextOptBlockName("inl_after"), caller);
        caller.addBasicBlockAfter(callBlock, afterBlock);
        List<IrBasicBlock> oldSuccs = getTerminatorTargets(callBlock.getTerminator());

        List<Instr> tailInstrs = new ArrayList<>(callBlock.getInstrList().subList(callIdx + 1, callBlock.getInstrList().size()));
        for (Instr instr : tailInstrs) {
            callBlock.detachInstr(instr);
            afterBlock.addInstr(instr);
        }
        for (IrBasicBlock succ : oldSuccs) {
            for (Instr instr : succ.getInstrList()) {
                if (!(instr instanceof PhiInstr phi)) break;
                phi.replaceIncomingBlock(callBlock, afterBlock);
            }
        }

        //2. 建立形参->实参、旧块->新块映射
        Map<IrValue, IrValue> valueMap = new HashMap<>();
        List<IrParameter> formalParams = callee.getParameterList();
        List<IrValue> actualArgs = call.getParamList();
        for (int i = 0; i < formalParams.size(); i++) valueMap.put(formalParams.get(i), actualArgs.get(i));

        List<IrBasicBlock> clonedBlocks = new ArrayList<>(calleeBlocks.size());
        IrBasicBlock anchor = callBlock;
        for (IrBasicBlock oldBB : calleeBlocks) {
            IrBasicBlock newBB = new IrBasicBlock(IrBuilder.nextOptBlockName("inl"), caller);
            caller.addBasicBlockAfter(anchor, newBB);
            anchor = newBB;
            valueMap.put(oldBB, newBB);
            clonedBlocks.add(newBB);
        }

        //3. 第一遍克隆：先建 Phi 空壳并提升 alloca 到 caller 入口，登记尚未映射的前向引用
        Set<IrValue> calleeInternalDefs = new HashSet<>(calleeBlocks);
        for (List<Instr> snap : calleeInstrSnapshots) calleeInternalDefs.addAll(snap);
        List<PhiInstr> oldPhis = new ArrayList<>(), newPhis = new ArrayList<>();
        List<Instr> pendingInstrs = new ArrayList<>();
        List<Integer> pendingIdx = new ArrayList<>();
        List<IrValue> pendingOldOp = new ArrayList<>();
        List<IrBasicBlock> returnBlocks = new ArrayList<>();
        List<IrValue> returnValues = new ArrayList<>();
        IrBasicBlock callerEntry = caller.getBasicBlocks().get(0);

        for (int bi = 0; bi < calleeBlocks.size(); bi++) {
            IrBasicBlock newBB = clonedBlocks.get(bi);
            for (Instr oldInstr : calleeInstrSnapshots.get(bi)) {
                if (oldInstr instanceof PhiInstr oldPhi) {
                    PhiInstr newPhi = new PhiInstr(IrBuilder.nextOptVarName(), oldPhi.getIrType());
                    newBB.addInstr(newPhi);
                    valueMap.put(oldPhi, newPhi);
                    oldPhis.add(oldPhi);
                    newPhis.add(newPhi);
                } else if (oldInstr instanceof AllocateInstr oldAlloc) {
                    AllocateInstr newAlloc = new AllocateInstr(IrBuilder.nextOptVarName(), oldAlloc.getTargetType());
                    callerEntry.addInstrAtHead(newAlloc);
                    valueMap.put(oldAlloc, newAlloc);
                } else if (oldInstr instanceof ReturnInstr oldRet) {
                    if (oldRet.getReturnValue() != null) {
                        returnBlocks.add(newBB);
                        returnValues.add(oldRet.getReturnValue());
                    }
                    newBB.addInstr(new JumpInstr(afterBlock));
                } else {
                    Instr cloned = OptUtil.cloneInstr(oldInstr, valueMap);
                    newBB.addInstr(cloned);
                    valueMap.put(oldInstr, cloned);
                    List<IrValue> oldOps = oldInstr.getUseValueList();
                    for (int opIdx = 0; opIdx < oldOps.size(); opIdx++) {
                        IrValue origOp = oldOps.get(opIdx);
                        if (calleeInternalDefs.contains(origOp) && !valueMap.containsKey(origOp)) {
                            pendingInstrs.add(cloned);
                            pendingIdx.add(opIdx);
                            pendingOldOp.add(origOp);
                        }
                    }
                }
            }
        }

        //4. 第二遍修复 Phi incoming 与登记的前向引用（绝不二次重映射实参）
        for (int i = 0; i < oldPhis.size(); i++) {
            List<IrValue> snapVals = phiValSnaps.get(oldPhis.get(i));
            List<IrBasicBlock> snapBlks = phiBlkSnaps.get(oldPhis.get(i));
            for (int k = 0; k < snapVals.size(); k++) {
                newPhis.get(i).addIncoming(OptUtil.mapVal(snapVals.get(k), valueMap),
                        (IrBasicBlock) OptUtil.mapVal(snapBlks.get(k), valueMap));
            }
        }
        for (int i = 0; i < pendingInstrs.size(); i++) {
            IrValue mapped = valueMap.get(pendingOldOp.get(i));
            if (mapped != null) pendingInstrs.get(i).setOperand(pendingIdx.get(i), mapped);
        }

        //5. 替换返回值并将原 call 改为跳向内联入口块
        if (call.getIrType() != IrBaseType.VOID) {
            if (returnValues.size() == 1) {
                call.replaceAllUsesWith(OptUtil.mapVal(returnValues.get(0), valueMap));
            } else if (returnValues.size() > 1) {
                PhiInstr retPhi = new PhiInstr(IrBuilder.nextOptVarName(), call.getIrType());
                for (int i = 0; i < returnValues.size(); i++) {
                    retPhi.addIncoming(OptUtil.mapVal(returnValues.get(i), valueMap), returnBlocks.get(i));
                }
                afterBlock.addInstrAtHead(retPhi);
                call.replaceAllUsesWith(retPhi);
            }
        }
        callBlock.removeInstr(call);
        callBlock.addInstr(new JumpInstr(clonedBlocks.get(0)));
    }

    private static List<IrBasicBlock> getTerminatorTargets(Instr term) {
        List<IrBasicBlock> targets = new ArrayList<>();
        if (term instanceof JumpInstr jump) targets.add(jump.getTargetBlock());
        else if (term instanceof BranchInstr br) {
            targets.add(br.getTrueBlock());
            if (br.getFalseBlock() != br.getTrueBlock()) targets.add(br.getFalseBlock());
        }
        return targets;
    }

    private static Map<IrFunction, Set<IrFunction>> buildCallGraph(IrModule module) {
        Map<IrFunction, Set<IrFunction>> graph = new HashMap<>();
        for (IrFunction f : module.getFunctions()) {
            Set<IrFunction> callees = new HashSet<>();
            for (IrBasicBlock bb : f.getBasicBlocks()) {
                for (Instr instr : bb.getInstrList()) {
                    if (instr instanceof CallInstr call) callees.add(call.getTargetFunction());
                }
            }
            graph.put(f, callees);
        }
        return graph;
    }

    private static Set<IrFunction> findRecursiveFunctions(IrModule module, Map<IrFunction, Set<IrFunction>> graph) {
        Set<IrFunction> recursive = new HashSet<>();
        for (IrFunction start : module.getFunctions()) {
            Set<IrFunction> visited = new HashSet<>();
            ArrayDeque<IrFunction> stack = new ArrayDeque<>(graph.getOrDefault(start, Collections.emptySet()));
            while (!stack.isEmpty()) {
                IrFunction curr = stack.pop();
                if (curr == start) { recursive.add(start); break; }
                if (visited.add(curr)) stack.addAll(graph.getOrDefault(curr, Collections.emptySet()));
            }
        }
        return recursive;
    }

    private static Map<IrFunction, Integer> countCallSites(IrModule module) {
        Map<IrFunction, Integer> counts = new HashMap<>();
        for (IrFunction f : module.getFunctions()) {
            for (IrBasicBlock bb : f.getBasicBlocks()) {
                for (Instr instr : bb.getInstrList()) {
                    if (instr instanceof CallInstr call) counts.merge(call.getTargetFunction(), 1, Integer::sum);
                }
            }
        }
        return counts;
    }

    private static Map<IrFunction, Integer> computeFuncSizes(IrModule module) {
        Map<IrFunction, Integer> sizes = new HashMap<>();
        for (IrFunction f : module.getFunctions()) sizes.put(f, countInstructions(f));
        return sizes;
    }

    private static int countInstructions(IrFunction f) {
        int total = 0;
        for (IrBasicBlock bb : f.getBasicBlocks()) total += bb.getInstrList().size();
        return total;
    }
}
