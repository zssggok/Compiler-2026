package optimize.midend;

import midend.llvm.IrBuilder;
import midend.llvm.instr.*;
import midend.llvm.instr.io.IoInstr;
import midend.llvm.use.IrUse;
import midend.llvm.use.IrUser;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import optimize.OptUtil;
import optimize.analysis.CfgAnalysis;
import optimize.analysis.LoopAnalysis;

import java.util.*;

//循环旋转（Loop Rotation）：将顶测 while 旋转为 if + 底测 do-while，每轮省去无条件回边跳转并暴露 rot_preheader
public class LoopRotatePass {

    private static final int MAX_HEADER_CLONE_INSTRS = 12;

    public static boolean runOnFunction(IrFunction function) {
        boolean anyChanged = false;
        for (int iter = 0; iter < 32; iter++) {
            LoopAnalysis loopAnalysis = new LoopAnalysis(function);
            boolean rotatedOne = false;
            for (LoopAnalysis.NaturalLoop loop : loopAnalysis.getLoopsInnerFirst()) {
                if (tryRotateLoop(loop, function, loopAnalysis.getCfg())) {
                    rotatedOne = true;
                    anyChanged = true;
                    break;
                }
            }
            if (!rotatedOne) break;
        }
        return anyChanged;
    }

    private static boolean tryRotateLoop(LoopAnalysis.NaturalLoop loop, IrFunction function, CfgAnalysis cfg) {
        IrBasicBlock header = loop.getHeader();
        if (loop.getLatches().size() != 1) return false;
        IrBasicBlock latch = loop.getLatches().get(0);
        if (latch == header) return false;
        if (!(latch.getTerminator() instanceof JumpInstr latchJump) || latchJump.getTargetBlock() != header) return false;
        if (!(header.getTerminator() instanceof BranchInstr headerBr)) return false;

        boolean trueInLoop = loop.contains(headerBr.getTrueBlock());
        boolean falseInLoop = loop.contains(headerBr.getFalseBlock());
        if (trueInLoop == falseInLoop) return false;
        IrBasicBlock bodyEntry = trueInLoop ? headerBr.getTrueBlock() : headerBr.getFalseBlock();
        IrBasicBlock exitBlock = trueInLoop ? headerBr.getFalseBlock() : headerBr.getTrueBlock();

        if (cfg.getPreds(bodyEntry).size() != 1 || cfg.getPreds(bodyEntry).get(0) != header) return false;

        /*
        Part1:收集并校验 header 的 Phi 与条件计算指令
         */
        List<PhiInstr> headerPhis = new ArrayList<>();
        List<Instr> headerCondInstrs = new ArrayList<>();
        for (Instr instr : header.getInstrList()) {
            if (instr instanceof PhiInstr phi) {
                headerPhis.add(phi);
            } else if (instr == headerBr) {
                break;
            } else {
                if (instr instanceof StoreInstr || instr instanceof CallInstr
                        || instr instanceof IoInstr || instr instanceof AllocateInstr) return false;
                //条件指令只能被 header 内的非 Phi 指令使用（被 header 自身 Phi 回边引用则属于状态更新，不能销毁）
                for (IrUse use : instr.getUseList()) {
                    IrUser user = use.getUser();
                    if (!(user instanceof Instr uInstr) || uInstr.getInBasicBlock() != header || uInstr instanceof PhiInstr) {
                        return false;
                    }
                }
                headerCondInstrs.add(instr);
            }
        }
        if (headerCondInstrs.size() > MAX_HEADER_CLONE_INSTRS) return false;

        IrBasicBlock preheader = LoopAnalysis.ensurePreheader(loop, function, cfg);
        Map<PhiInstr, IrValue> initValues = new LinkedHashMap<>(), nextValues = new LinkedHashMap<>();
        for (PhiInstr phi : headerPhis) {
            IrValue initVal = phi.getIncomingValueForBlock(preheader);
            IrValue nextVal = phi.getIncomingValueForBlock(latch);
            if (initVal == null || nextVal == null) return false;
            initValues.put(phi, initVal);
            nextValues.put(phi, nextVal);
        }

        boolean exitOnlyFromHeader = cfg.getPreds(exitBlock).size() == 1 && cfg.getPreds(exitBlock).get(0) == header;
        if (!exitOnlyFromHeader) {
            for (PhiInstr phi : headerPhis) {
                for (IrUse use : phi.getUseList()) {
                    if (use.getUser() instanceof Instr uInstr) {
                        IrBasicBlock uBB = uInstr.getInBasicBlock();
                        if (uBB != null && !loop.contains(uBB) && !(uInstr instanceof PhiInstr && uBB == exitBlock)) {
                            return false;
                        }
                    }
                }
            }
        }

        /*
        Part2:执行旋转——复制条件到 guard 和 latch，并将 header Phi 迁移到 bodyEntry
         */
        IrBasicBlock rotPreheader = new IrBasicBlock(IrBuilder.nextOptBlockName("rot_pre"), function);
        function.addBasicBlockBefore(bodyEntry, rotPreheader);
        rotPreheader.addInstr(new JumpInstr(bodyEntry));

        //在 guard(preheader) 末尾克隆初始条件判断
        preheader.removeInstr(preheader.getTerminator());
        Map<IrValue, IrValue> guardMap = new HashMap<>(initValues);
        for (Instr condInstr : headerCondInstrs) {
            Instr cloned = OptUtil.cloneInstr(condInstr, guardMap);
            preheader.addInstr(cloned);
            guardMap.put(condInstr, cloned);
        }
        IrValue guardCond = OptUtil.mapVal(headerBr.getCondition(), guardMap);
        preheader.addInstr(trueInLoop ? new BranchInstr(guardCond, rotPreheader, exitBlock)
                : new BranchInstr(guardCond, exitBlock, rotPreheader));

        //在 latch 末尾克隆回边条件判断
        latch.removeInstr(latchJump);
        Map<IrValue, IrValue> latchMap = new HashMap<>(nextValues);
        for (Instr condInstr : headerCondInstrs) {
            Instr cloned = OptUtil.cloneInstr(condInstr, latchMap);
            latch.addInstr(cloned);
            latchMap.put(condInstr, cloned);
        }
        IrValue latchCond = OptUtil.mapVal(headerBr.getCondition(), latchMap);
        latch.addInstr(trueInLoop ? new BranchInstr(latchCond, bodyEntry, exitBlock)
                : new BranchInstr(latchCond, exitBlock, bodyEntry));

        //在 bodyEntry 头部重建 Phi
        Map<PhiInstr, PhiInstr> oldToNewBodyPhi = new LinkedHashMap<>();
        for (PhiInstr oldPhi : headerPhis) {
            PhiInstr newPhi = new PhiInstr(IrBuilder.nextOptVarName(), oldPhi.getIrType());
            bodyEntry.addInstrAtHead(newPhi);
            oldToNewBodyPhi.put(oldPhi, newPhi);
        }
        for (PhiInstr oldPhi : headerPhis) {
            IrValue nextVal = nextValues.get(oldPhi);
            if (nextVal instanceof PhiInstr np && oldToNewBodyPhi.containsKey(np)) nextVal = oldToNewBodyPhi.get(np);
            oldToNewBodyPhi.get(oldPhi).addIncoming(initValues.get(oldPhi), rotPreheader);
            oldToNewBodyPhi.get(oldPhi).addIncoming(nextVal, latch);
        }

        //更新 exitBlock 原有 Phi
        for (Instr instr : exitBlock.getInstrList()) {
            if (!(instr instanceof PhiInstr exitPhi)) break;
            IrValue valFromHeader = exitPhi.getIncomingValueForBlock(header);
            if (valFromHeader != null) {
                exitPhi.removeIncomingBlock(header);
                IrValue guardVal = (valFromHeader instanceof PhiInstr hp && initValues.containsKey(hp)) ? initValues.get(hp) : valFromHeader;
                IrValue latchVal = (valFromHeader instanceof PhiInstr hp && nextValues.containsKey(hp)) ? nextValues.get(hp) : valFromHeader;
                if (latchVal instanceof PhiInstr lp && oldToNewBodyPhi.containsKey(lp)) latchVal = oldToNewBodyPhi.get(lp);
                exitPhi.addIncoming(guardVal, preheader);
                exitPhi.addIncoming(latchVal, latch);
            }
        }

        //替换原 headerPhi 的所有引用（仅在 exitOnlyFromHeader 为真时为循环外引用建 exitPhi）
        for (PhiInstr oldPhi : headerPhis) {
            PhiInstr bodyPhi = oldToNewBodyPhi.get(oldPhi);
            if (exitOnlyFromHeader && hasOutsideUse(oldPhi, loop)) {
                PhiInstr exitPhi = new PhiInstr(IrBuilder.nextOptVarName(), oldPhi.getIrType());
                IrValue latchVal = nextValues.get(oldPhi);
                if (latchVal instanceof PhiInstr lp && oldToNewBodyPhi.containsKey(lp)) latchVal = oldToNewBodyPhi.get(lp);
                exitPhi.addIncoming(initValues.get(oldPhi), preheader);
                exitPhi.addIncoming(latchVal, latch);
                exitBlock.addInstrAtHead(exitPhi);
                oldPhi.replaceUsesWithIf(exitPhi, user -> user instanceof Instr u && u.getInBasicBlock() != null && !loop.contains(u.getInBasicBlock()));
            }
            oldPhi.replaceAllUsesWith(bodyPhi);
        }

        function.removeBasicBlock(header);
        return true;
    }

    private static boolean hasOutsideUse(PhiInstr phi, LoopAnalysis.NaturalLoop loop) {
        for (IrUse use : phi.getUseList()) {
            if (use.getUser() instanceof Instr u && u.getInBasicBlock() != null && !loop.contains(u.getInBasicBlock())) {
                return true;
            }
        }
        return false;
    }
}
