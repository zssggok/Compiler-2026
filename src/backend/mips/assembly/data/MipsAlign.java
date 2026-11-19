package backend.mips.assembly.data;

public class MipsAlign extends MipsDataAssembly {
    private final int power;

    public MipsAlign(int power) {
        this.power = power;
    }

    @Override
    public String toString() {
        return ".align " + power;
    }
}