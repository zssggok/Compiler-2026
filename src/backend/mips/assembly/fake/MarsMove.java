package backend.mips.assembly.fake;

import backend.mips.Register;

public class MarsMove extends MipsMars {
    private final Register target;
    private final Register source;

    public MarsMove(Register target, Register source) {
        this.target = target;
        this.source = source;
    }

    @Override
    public String toString() {
        return "move " + target + ", " + source;
    }
}