package optimize.midend;

import midend.llvm.instr.*;
import midend.llvm.type.IrType;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import optimize.OptUtil;
import optimize.OptimizeConfig;
import optimize.analysis.DomAnalysis;
import optimize.analysis.SideEffectAnalysis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class CommonSubexpressionPass {
    private record Constant(IrType type, int value) {}
    private record Expression(Object opcode, Object first, Object second) {
        Expression swapped() {
            return new Expression(opcode, second, first);
        }
    }

    private CommonSubexpressionPass() {}

    public static boolean runOnFunction(IrFunction function, SideEffectAnalysis effects) {
        var blocks = function.getBasicBlocks();
        if (blocks.isEmpty()) return false;
        if (blocks.size() <= 512) {
            return visit(blocks.get(0), new DomAnalysis(function), effects, new HashMap<>());
        }
        boolean changed = false;
        for (IrBasicBlock block : blocks) {
            changed |= visit(block, null, effects, new HashMap<>());
        }
        return changed;
    }

    private static boolean visit(IrBasicBlock block, DomAnalysis dom, SideEffectAnalysis effects,
                                 Map<Expression, Instr> available) {
        ArrayList<Expression> added = new ArrayList<>();
        boolean changed = false;
        for (Instr instr : new ArrayList<>(block.getInstrList())) {
            Expression key = expressionOf(instr, effects);
            if (key == null) continue;
            Instr existing = available.get(key);
            if (existing == null && instr instanceof AluInstr alu && OptUtil.isCommutative(alu.getAluOp())) {
                existing = available.get(key.swapped());
            }
            if (existing == null) {
                available.put(key, instr);
                added.add(key);
            } else {
                instr.replaceAllUsesWith(existing);
                instr.eraseFromParent();
                changed = true;
            }
        }
        if (dom != null) {
            for (IrBasicBlock child : dom.getDomChildren(block)) {
                changed |= visit(child, dom, effects, available);
            }
        }
        added.forEach(available::remove);
        return changed;
    }

    private static Expression expressionOf(Instr instr, SideEffectAnalysis effects) {
        if (instr instanceof CallInstr call) {
            if (effects != null && call.getIrType() != IrBaseType.VOID
                    && effects.isStrictlyPure(call.getTargetFunction())) {
                return new Expression(CallInstr.class, call.getTargetFunction(),
                        call.getParamList().stream().map(CommonSubexpressionPass::operand).toList());
            }
            return null;
        }
        if (!OptimizeConfig.ENABLE_CSE) return null;
        if (instr instanceof AluInstr alu) {
            return new Expression(alu.getAluOp(), operand(alu.getValueL()), operand(alu.getValueR()));
        }
        if (instr instanceof CompareInstr cmp) {
            return new Expression(cmp.getCompareOp(), operand(cmp.getValueL()), operand(cmp.getValueR()));
        }
        if (instr instanceof GepInstr gep) {
            return new Expression(GepInstr.class, gep.getPointer(), operand(gep.getOffset()));
        }
        if (instr instanceof ExtendInstr || instr instanceof TruncInstr) {
            return new Expression(instr.getClass(), operand(instr.getUseValueList().get(0)), instr.getIrType());
        }
        return null;
    }

    private static Object operand(IrValue value) {
        Integer constant = OptUtil.getConstInt(value);
        return constant == null ? value : new Constant(value.getIrType(), constant);
    }
}
