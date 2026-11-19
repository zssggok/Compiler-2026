package backend.mips;

import backend.mips.assembly.MipsAssembly;

import java.util.ArrayList;

public class MipsModule {
    private final ArrayList<MipsAssembly> dataSegment;
    private final ArrayList<MipsAssembly> textSegment;

    public MipsModule() {
        dataSegment = new ArrayList<>();
        textSegment = new ArrayList<>();
    }

    public void addToData(MipsAssembly assembly) {
        dataSegment.add(assembly);
    }

    public void addToText(MipsAssembly assembly) {
        textSegment.add(assembly);
    }

    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();

        builder.append(".data\n");
        for (MipsAssembly assembly : dataSegment) {
            builder.append(assembly).append("\n");
        }

        builder.append("\n.text\n");
        for (MipsAssembly assembly : textSegment) {
            builder.append(assembly).append("\n");
        }

        return builder.toString();
    }
}