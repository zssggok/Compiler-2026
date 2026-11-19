package backend.mips.assembly.fake;

import backend.mips.Register;

public class MarsLi extends MipsMars {
    private final Register target;
    private final int value;

    public MarsLi(Register target, int value) {
        this.target = target;
        this.value = value;
    }

    @Override
    public String toString() {
        return "li " + target + ", " + value;
    }
}