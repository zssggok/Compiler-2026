package backend.mips.assembly;

import backend.mips.Register;

import java.util.Locale;

public class MipsMdu extends MipsAssembly {
    public enum MduType {
        MULT,
        DIV,
        MFHI,
        MFLO,
        MTHI,
        MTLO
    }

    private final MduType mduType;
    private final Register first;
    private final Register second;

    public MipsMdu(MduType mduType, Register first, Register second) {
        //mult rs, rt / div rs, rt
        super(MipsType.MDU);

        this.mduType = mduType;
        this.first = first;
        this.second = second;
    }

    public MipsMdu(MduType mduType, Register register) {
        // mfhi rd / mflo rd / mthi rs / mtlo rs
        super(MipsType.MDU);

        this.mduType = mduType;
        this.first = register;
        this.second = null;
    }

    @Override
    public String toString() {
        String operation = mduType.name().toLowerCase(Locale.ROOT);

        if (second == null) {
            return operation + " " + first;
        }
        else {
            return operation + " " + first + ", " + second;
        }
    }
}