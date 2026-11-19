package backend.mips.assembly;

import backend.mips.Register;

import java.util.Locale;

public class MipsJump extends MipsAssembly {
    public enum JumpType {
        J,
        JAL,
        JR
    }

    private final JumpType jumpType;
    private final String label;
    private final Register register;

    public MipsJump(JumpType jumpType, String label) {
        super(MipsType.JUMP);

        this.jumpType = jumpType;
        this.label = label;
        this.register = null;
    }

    public MipsJump(JumpType jumpType, Register register) {
        super(MipsType.JUMP);

        this.jumpType = jumpType;
        this.label = null;
        this.register = register;
    }

    @Override
    public String toString() {
        String operation = jumpType.name().toLowerCase(Locale.ROOT);

        return switch (jumpType) {
            case J, JAL -> operation + " " + label;
            case JR -> operation + " " + register;
        };
    }
}