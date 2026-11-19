package backend.mips.assembly;

import backend.mips.Register;

import java.util.Locale;

public class MipsCompare extends MipsAssembly {
    public enum CompareType {
        EQ,
        NE,
        LT,
        LE,
        GT,
        GE
    }

    private final CompareType compareType;
    private final Register rd;
    private final Register rs;
    private final Register rt;

    public MipsCompare(CompareType compareType, Register rd, Register rs, Register rt) {
        super(MipsType.COMPARE);

        this.compareType = compareType;
        this.rd = rd;
        this.rs = rs;
        this.rt = rt;
    }

    @Override
    public String toString() {
        String operation = switch (compareType) {
            case EQ -> "seq";
            case NE -> "sne";
            case LT -> "slt";
            case LE -> "sle";
            case GT -> "sgt";
            case GE -> "sge";
        };

        return operation + " " + rd + ", " + rs + ", " + rt;
    }
}