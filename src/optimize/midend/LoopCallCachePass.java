package optimize.midend;

import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstantChar;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import optimize.analysis.LoopAnalysis;
import optimize.analysis.SideEffectAnalysis;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

public final class LoopCallCachePass {
    private record Candidate(LoopAnalysis.NaturalLoop loop, CallInstr call) {}

    private LoopCallCachePass() {}

    public static boolean runOnFunction(IrFunction function, SideEffectAnalysis effects) {
        if (function.getBasicBlocks().size() > 512) return false;
        Set<CallInstr> cached = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            LoopAnalysis analysis = new LoopAnalysis(function);
            Candidate candidate = findCandidate(analysis, effects, cached);
            if (candidate == null) break;
            cache(function, analysis, candidate);
            cached.add(candidate.call());
        }
        return !cached.isEmpty();
    }

    private static Candidate findCandidate(LoopAnalysis analysis, SideEffectAnalysis effects,
                                           Set<CallInstr> cached) {
        for (var loop : analysis.getLoopsInnerFirst()) {
            if (loop.getLatches().size() != 1
                    || analysis.getCfg().getPreds(loop.getHeader()).stream().noneMatch(p -> !loop.contains(p))) {
                continue;
            }
            boolean hasSideEntry = loop.getBlocks().stream().anyMatch(block -> block != loop.getHeader()
                    && analysis.getCfg().getPreds(block).stream().anyMatch(pred -> !loop.contains(pred)));
            if (hasSideEntry) continue;

            for (IrBasicBlock block : loop.getBlocks()) {
                if (analysis.getInnerLoop(block) != loop
                        || !analysis.getDom().dominates(block, loop.getLatches().get(0))) continue;
                for (Instr instr : block.getInstrList()) {
                    if (!(instr instanceof CallInstr call) || cached.contains(call) || call.getUseList().isEmpty()) continue;
                    if (call.getIrType() != IrBaseType.INT32 && call.getIrType() != IrBaseType.INT8) continue;
                    if (!effects.isStrictlyPure(call.getTargetFunction())
                            || !isWorthCaching(call.getTargetFunction())) continue;
                    if (call.getParamList().stream().allMatch(v -> LoopInvariantOptPass.isValueLoopInvariant(v, loop))) {
                        return new Candidate(loop, call);
                    }
                }
            }
        }
        return null;
    }

    private static boolean isWorthCaching(IrFunction function) {
        return function.getBasicBlocks().stream().anyMatch(block ->
                block.getInstrList().stream().anyMatch(CallInstr.class::isInstance));
    }

    private static void cache(IrFunction function, LoopAnalysis analysis, Candidate candidate) {
        var loop = candidate.loop();
        CallInstr call = candidate.call();
        IrBasicBlock origin = call.getInBasicBlock();
        IrBasicBlock preheader = LoopAnalysis.ensurePreheader(loop, function, analysis.getCfg());
        IrBasicBlock evaluate = new IrBasicBlock(IrBuilder.nextOptBlockName("call_eval"));
        IrBasicBlock join = new IrBasicBlock(IrBuilder.nextOptBlockName("call_join"));
        function.addBasicBlockAfter(origin, evaluate);
        function.addBasicBlockAfter(evaluate, join);

        int index = origin.getInstrList().indexOf(call);
        for (Instr instr : new ArrayList<>(origin.getInstrList().subList(index + 1, origin.getInstrList().size()))) {
            origin.detachInstr(instr);
            join.addInstr(instr);
        }
        for (IrBasicBlock successor : analysis.getCfg().getSuccs(origin)) {
            for (Instr instr : successor.getInstrList()) {
                if (!(instr instanceof PhiInstr phi)) break;
                phi.replaceIncomingBlock(origin, join);
            }
        }

        // Start empty. Only a path which originally reached the call evaluates it.
        IrBasicBlock oldLatch = loop.getLatches().get(0);
        IrBasicBlock latch = oldLatch == origin ? join : oldLatch;
        IrConstantInt zero = new IrConstantInt(0);
        IrValue emptyValue = call.getIrType() == IrBaseType.INT8 ? new IrConstantChar(0) : zero;
        PhiInstr ready = new PhiInstr(IrBuilder.nextOptVarName(), IrBaseType.INT32);
        PhiInstr saved = new PhiInstr(IrBuilder.nextOptVarName(), call.getIrType());
        PhiInstr result = new PhiInstr(IrBuilder.nextOptVarName(), call.getIrType());
        ready.addIncoming(zero, preheader);
        ready.addIncoming(new IrConstantInt(1), latch);
        saved.addIncoming(emptyValue, preheader);
        saved.addIncoming(result, latch);
        loop.getHeader().addInstrAtHead(saved);
        loop.getHeader().addInstrAtHead(ready);

        call.replaceAllUsesWith(result);
        result.addIncoming(saved, origin);
        result.addIncoming(call, evaluate);
        join.addInstrAtHead(result);

        origin.detachInstr(call);
        evaluate.addInstr(call);
        evaluate.addInstr(new JumpInstr(join));
        CompareInstr hasValue = new CompareInstr(IrBuilder.nextOptVarName(), CompareInstr.CompareOp.NE, ready, zero);
        origin.addInstr(hasValue);
        origin.addInstr(new BranchInstr(hasValue, join, evaluate));
    }
}
