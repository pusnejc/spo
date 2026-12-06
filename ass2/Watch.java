package ass2;

import java.util.function.IntSupplier;

// a watched value (register, memory byte or word); Machine stops when it changes
public class Watch {
    private final String name;
    private final IntSupplier source;
    private int before, after;

    public Watch(String name, IntSupplier source) {
        this.name = name;
        this.source = source;
    }

    public String getName() { return name; }
    public int getBefore() { return before; }
    public int getAfter() { return after; }
    public int getValue() { return source.getAsInt(); }  // current value

    // value before the instruction
    void snapshot() {
        before = source.getAsInt();
    }

    // value after the instruction, true if it differs
    boolean changed() {
        after = source.getAsInt();
        return after != before;
    }
}
