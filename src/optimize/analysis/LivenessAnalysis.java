package optimize.analysis;

import midend.llvm.constant.IrConstant;
import midend.llvm.instr.*;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.*;

import java.util.*;

//活跃变量分析（支持展开被后端折叠的 CompareInstr / GepInstr 操作数）
public class LivenessAnalysis {
    private final IrFunction function;
    private final CfgAnalysis cfg;
    private final Set<Instr> foldedInstrs;
    private final Map<IrBasicBlock, Set<IrValue>> liveIn = new HashMap<>();
    private final Map<IrBasicBlock, Set<IrValue>> liveOut = new HashMap<>();

    public LivenessAnalysis(IrFunction function) { this(new CfgAnalysis(function), Collections.emptySet()); }
    public LivenessAnalysis(CfgAnalysis cfg) { this(cfg, Collections.emptySet()); }

    public LivenessAnalysis(CfgAnalysis cfg, Set<Instr> foldedInstrs) {
        this.cfg = cfg;
        this.function = cfg.getFunction();
        this.foldedInstrs = foldedInstrs != null ? foldedInstrs : Collections.emptySet();
        analyze();
    }

    public static boolean isVirtualReg(IrValue value) {
        if (value == null || value instanceof IrConstant || value instanceof IrGlobalValue
                || value instanceof IrBasicBlock || value instanceof IrFunction) {
            return false;
        }
        if (value instanceof Instr instr && instr.getIrType() == IrBaseType.VOID) return false;
        return value instanceof IrParameter || value instanceof Instr;
    }

    public static IrValue getDef(Instr instr) {
        if (instr instanceof MoveInstr move) return isVirtualReg(move.getDst()) ? move.getDst() : null;
        return instr.getIrType() != IrBaseType.VOID ? instr : null;
    }

    public static List<IrValue> getUses(Instr instr) {
        List<IrValue> uses = new ArrayList<>();
        if (instr instanceof MoveInstr move) {
            if (isVirtualReg(move.getSrc())) uses.add(move.getSrc());
        } else if (instr instanceof PhiInstr phi) {
            for (int i = 0; i < phi.getIncomingCount(); i++) {
                IrValue v = phi.getIncomingValue(i);
                if (isVirtualReg(v)) uses.add(v);
            }
        } else {
            for (IrValue op : instr.getUseValueList()) {
                if (isVirtualReg(op)) uses.add(op);
            }
        }
        return uses;
    }

    //展开被后端折叠的指令操作数，确保活跃期覆盖到消费点
    public static List<IrValue> getEffectiveUses(Instr instr, Set<Instr> foldedInstrs) {
        if (foldedInstrs != null && foldedInstrs.contains(instr)) return Collections.emptyList();
        List<IrValue> raw = getUses(instr);
        if (foldedInstrs == null || foldedInstrs.isEmpty()) return raw;
        List<IrValue> expanded = new ArrayList<>();
        ArrayDeque<IrValue> queue = new ArrayDeque<>(raw);
        while (!queue.isEmpty()) {
            IrValue v = queue.poll();
            if (v instanceof Instr vInstr && foldedInstrs.contains(vInstr)) {
                queue.addAll(getUses(vInstr));
            } else if (isVirtualReg(v)) {
                expanded.add(v);
            }
        }
        return expanded;
    }

    private void analyze() {
        List<IrBasicBlock> rpo = cfg.getRpoBlocks();
        Map<IrBasicBlock, Set<IrValue>> defMap = new HashMap<>();

        for (IrBasicBlock bb : rpo) {
            Set<IrValue> use = new HashSet<>(), def = new HashSet<>();
            for (Instr instr : bb.getInstrList()) {
                if (foldedInstrs.contains(instr)) continue;
                for (IrValue u : getEffectiveUses(instr, foldedInstrs)) {
                    if (!def.contains(u)) use.add(u);
                }
                IrValue d = getDef(instr);
                if (d != null) def.add(d);
            }
            defMap.put(bb, def);
            liveIn.put(bb, new HashSet<>(use));
            liveOut.put(bb, new HashSet<>());
        }

        //倒序 RPO 反向不动点迭代
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = rpo.size() - 1; i >= 0; i--) {
                IrBasicBlock bb = rpo.get(i);
                Set<IrValue> out = liveOut.get(bb);
                int oldOut = out.size();
                for (IrBasicBlock succ : cfg.getSuccs(bb)) {
                    Set<IrValue> succIn = liveIn.get(succ);
                    if (succIn != null) out.addAll(succIn);
                }
                if (out.size() != oldOut) changed = true;

                Set<IrValue> in = liveIn.get(bb);
                int oldIn = in.size();
                Set<IrValue> def = defMap.get(bb);
                for (IrValue v : out) {
                    if (!def.contains(v)) in.add(v);
                }
                if (in.size() != oldIn) changed = true;
            }
        }
    }

    public Set<IrValue> getLiveIn(IrBasicBlock bb) { return liveIn.getOrDefault(bb, Collections.emptySet()); }
    public Set<IrValue> getLiveOut(IrBasicBlock bb) { return liveOut.getOrDefault(bb, Collections.emptySet()); }
    public CfgAnalysis getCfg() { return cfg; }
    public IrFunction getFunction() { return function; }
}
