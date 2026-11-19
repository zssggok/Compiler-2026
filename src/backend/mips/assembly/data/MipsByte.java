package backend.mips.assembly.data;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

public class MipsByte extends MipsDataAssembly {
    private final String name;
    private final ArrayList<Integer> values;

    public MipsByte(String name, int value) {
        this(name, List.of(value));
    }

    public MipsByte(String name, List<Integer> values) {
        this.name = name;
        this.values = new ArrayList<>();

        for (int value : values) {
            this.values.add(value & 0xff);
        }
    }

    @Override
    public String toString() {
        StringJoiner joiner = new StringJoiner(", ");

        for (int value : values) {
            joiner.add(Integer.toString(value));
        }

        return name + ": .byte " + joiner;
    }
}