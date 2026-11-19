package backend.mips.assembly;

import backend.mips.Register;

import java.util.Locale;

public class MipsBranch extends MipsAssembly {
    public enum BranchType {
        BEQ,
        BNE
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

    @Override
    public String toString() {
        String operation = branchType.name().toLowerCase(Locale.ROOT);

        return operation + " " + rs + ", " + rt + ", " + label;
    }
}