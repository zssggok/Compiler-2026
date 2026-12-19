package backend.mips.assembly;

import backend.mips.Register;

import java.util.Locale;

public class MipsAlu extends MipsAssembly {
    public enum AluType {
        ADDU,
        SUBU,
        MUL,
        AND,
        OR,
        XOR,
        NOR,
        SLT,
        SLTU,

        ADDIU,
        ANDI,
        ORI,
        XORI,
        SLTI,
        SLTIU,

        SLL,
        SRL,
        SRA,
        SLLV,
        SRLV,
        SRAV
    }

    private final AluType aluType;
    private final Register rd;
    private final Register rs;

    private final Register rt;
    private final Integer immediate;

    //三寄存器指令
    public MipsAlu(AluType aluType, Register rd, Register rs, Register rt) {
        super(MipsType.ALU);

        this.aluType = aluType;
        this.rd = rd;
        this.rs = rs;
        this.rt = rt;
        this.immediate = null;
    }

    //立即数指令
    public MipsAlu(AluType aluType, Register rd, Register rs, int immediate) {
        super(MipsType.ALU);

        this.aluType = aluType;
        this.rd = rd;
        this.rs = rs;
        this.rt = null;
        this.immediate = immediate;
    }

    @Override
    public String toString() {
        String operation = aluType.name().toLowerCase(Locale.ROOT);

        if (immediate == null) {
            return operation + " " + rd + ", " + rs + ", " + rt;
        } else {
            return operation + " " + rd + ", " + rs + ", " + immediate;
        }
    }
}