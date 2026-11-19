package backend.mips.assembly;

import backend.mips.Register;

import java.util.Locale;

public class MipsLsu extends MipsAssembly {
    public enum LsuType {
        LW,
        SW,
        LBU,
        SB
    }

    private final LsuType lsuType;
    private final Register register;
    private final Register base;
    private final int offset;

    public MipsLsu(LsuType lsuType, Register register, Register base, int offset) {
        super(MipsType.LSU);

        this.lsuType = lsuType;
        this.register = register;
        this.base = base;
        this.offset = offset;
    }

    @Override
    public String toString() {
        String operation = lsuType.name().toLowerCase(Locale.ROOT);

        return operation + " " + register + ", " + offset + "(" + base + ")";
    }
}