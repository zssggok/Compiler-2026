package optimize.midend;

import midend.llvm.instr.CallInstr;
import midend.llvm.instr.AllocateInstr;
import midend.llvm.instr.GepInstr;
import midend.llvm.instr.Instr;
import midend.llvm.instr.LoadInstr;
import midend.llvm.instr.StoreInstr;
import midend.llvm.instr.io.GetStringInstr;
import midend.llvm.type.IrPointerType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrValue;
import optimize.OptUtil;
import optimize.OptimizeConfig;
import optimize.analysis.SideEffectAnalysis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class LocalLoadForwardPass {
    private record Address(IrValue base, Object index) {}
    private record Available(IrValue value, IrValue object, boolean crossedStore) {}

    private LocalLoadForwardPass() {}

    public static boolean runOnFunction(IrFunction function) {
        boolean changed = false;
        for (IrBasicBlock block : function.getBasicBlocks()) {
            Map<Address, Available> available = new HashMap<>();
            for (Instr instr : new ArrayList<>(block.getInstrList())) {
                if (instr instanceof LoadInstr load) {
                    Address address = addressOf(load.getPointer());
                    Available previous = available.get(address);
                    if (previous == null || !previous.value().getIrType().equals(load.getIrType())
                            || (!OptimizeConfig.ENABLE_LOAD_FORWARDING && !previous.crossedStore())) {
                        if (available.size() >= 32) available.clear();
                        available.put(address, new Available(load, knownObject(load.getPointer()), false));
                    } else {
                        load.replaceAllUsesWith(previous.value());
                        load.eraseFromParent();
                        changed = true;
                    }
                } else if (instr instanceof StoreInstr store) {
                    IrValue pointer = store.getPointer();
                    IrValue value = store.getValue();
                    IrValue object = knownObject(pointer);
                    if (OptimizeConfig.ENABLE_DISJOINT_STORE_FORWARDING && object != null) {
                        available.values().removeIf(entry -> entry.object() == null || entry.object() == object);
                        available.replaceAll((address, entry) -> new Available(entry.value(), entry.object(), true));
                    } else {
                        available.clear();
                    }
                    if (((IrPointerType) pointer.getIrType()).getTargetType().equals(value.getIrType())) {
                        if (available.size() >= 32) available.clear();
                        available.put(addressOf(pointer), new Available(value, object, false));
                    }
                } else if (instr instanceof CallInstr || instr instanceof GetStringInstr) {
                    available.clear();
                }
            }
        }
        return changed;
    }

    private static IrValue knownObject(IrValue pointer) {
        IrValue root = SideEffectAnalysis.getBaseObject(pointer);
        return root instanceof AllocateInstr || root instanceof IrGlobalValue ? root : null;
    }

    private static Address addressOf(IrValue pointer) {
        if (pointer instanceof GepInstr gep) {
            Integer offset = OptUtil.getConstInt(gep.getOffset());
            return new Address(gep.getPointer(), offset == null ? gep.getOffset() : offset);
        }
        return new Address(pointer, null);
    }
}
