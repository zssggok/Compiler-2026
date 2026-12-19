package backend.mips.assembly;

import backend.mips.MipsBuilder;

public abstract class MipsAssembly {
    private final MipsType mipsType;

    protected MipsAssembly(MipsType mipsType) {
        this(mipsType, true);
    }

    protected MipsAssembly(MipsType mipsType, boolean autoAdd) {
        this.mipsType = mipsType;
        if (autoAdd) {
            MipsBuilder.addAssembly(this);
        }
    }

    public MipsType getMipsType() {
        return mipsType;
    }

    @Override
    public abstract String toString();
}