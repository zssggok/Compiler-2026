package backend.mips.assembly.data;

public class MipsSpace extends MipsDataAssembly {
    private final String name;
    private final int byteSize;

    public MipsSpace(String name, int byteSize) {
        this.name = name;
        this.byteSize = byteSize;
    }

    @Override
    public String toString() {
        return name + ": .space " + byteSize;
    }
}