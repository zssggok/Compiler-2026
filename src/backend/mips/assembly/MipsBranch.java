package backend.mips.assembly;

import backend.mips.Register;

import java.util.Locale;

public class MipsBranch extends MipsAssembly {
    public enum BranchType {
        BEQ,
        BNE,
        BLEZ,
        BGTZ,
        BLTZ,
        BGEZ
    }

    private final BranchType branchType;
    private final Register rs;
    private final Register rt;
    private final String label;

    public MipsBranch(BranchType branchType, Register rs, Register rt, String label) {
        super(MipsType.BRANCH);

        this.branchType = branchType;
        this.rs = rs;
        this.rt = rt;
        this.label = label;
    }

    public MipsBranch(BranchType branchType, Register rs, String label) {
        super(MipsType.BRANCH);

        this.branchType = branchType;
        this.rs = rs;
        this.rt = null;
        this.label = label;
    }

    @Override
    public String toString() {
        String operation = branchType.name().toLowerCase(Locale.ROOT);

        if (rt == null) {
            return operation + " " + rs + ", " + label;
        }
        return operation + " " + rs + ", " + rt + ", " + label;
    }
}