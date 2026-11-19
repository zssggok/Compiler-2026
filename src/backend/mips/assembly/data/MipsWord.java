package backend.mips.assembly.data;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

public class MipsWord extends MipsDataAssembly {
    private final String name;
    private final ArrayList<Integer> values;

    public MipsWord(String name, int value) {
        this(name, List.of(value));
    }

    public MipsWord(String name, List<Integer> values) {
        this.name = name;
        this.values = new ArrayList<>(values);
    }

    @Override
    public String toString() {
        StringJoiner joiner = new StringJoiner(", ");

        for (int value : values) {
            joiner.add(Integer.toString(value));
        }

        return name + ": .word " + joiner;
    }
}