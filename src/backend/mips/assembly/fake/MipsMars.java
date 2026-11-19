package backend.mips.assembly.fake;

import backend.mips.assembly.MipsAssembly;
import backend.mips.assembly.MipsType;

public abstract class MipsMars extends MipsAssembly {
    protected MipsMars() {
        super(MipsType.MARS);
    }
}