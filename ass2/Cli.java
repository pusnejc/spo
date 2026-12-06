package ass2;

import java.io.Reader;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.function.IntSupplier;

import sun.misc.Signal;

public class Cli {
    private final Machine machine;
    private final BufferedReader in;

    public Cli(Machine machine) {
        this.machine = machine;
        in = new BufferedReader(new InputStreamReader(System.in));

        // Ctrl+C: stop the running program, or quit if nothing is running
        Signal.handle(new Signal("INT"), sig -> {
            if (machine.isRunning()) machine.stop();
            else System.exit(0);
        });
    }

    // ================ Main loop ================

    public void run() {
        while (true) {
            System.out.print("> ");
            String line;
            try {
                line = in.readLine();
            } catch (IOException e) {
                return;
            }
            if (line == null) return;
            String[] parts = line.trim().split("\\s+");

            try {
                switch (parts[0]) {
                    case "" -> { }
                    case "load"  -> {
                        require(parts, 2, "load <file>");
                        load(parts[1]);
                    }
                    case "start" -> start();
                    case "step"  -> step();
                    case "break" -> {
                        if (parts.length < 2) listBreakpoints();
                        else if (parts[1].equals("clear")) clearBreakpoints();
                        else toggleBreakpoint(parseInt(parts[1], 16));
                    }
                    case "watch" -> {
                        if (parts.length < 2) listWatches();
                        else if (parts[1].equals("clear")) clearWatches();
                        else toggleWatch(parseWatch(parts));
                    }
                    case "regs"  -> regs();
                    case "mem"   -> {
                        require(parts, 2, "mem <addr> [len]");
                        int addr = parseInt(parts[1], 16);
                        int len = (parts.length > 2) ? parseInt(parts[2], 10) : 16;
                        mem(addr, len);
                    }
                    case "speed" -> {
                        require(parts, 2, "speed <hz>");
                        speed(parseInt(parts[1], 10));
                    }
                    case "help"  -> help();
                    case "quit"  -> { return; }
                    default -> System.err.println("Unknown command: " + parts[0]);
                }
            } catch (IllegalArgumentException e) {
                System.err.println(e.getMessage());
            }
        }
    }

    // ===========================================

    // ================ Commands ================

    public void load(String path) {
        try (Reader r = new FileReader(path)) {
            if (machine.loadSection(r)) System.out.printf("Loaded, PC=0x%06X%n", machine.getPC());
        } catch (IOException e) {
            System.err.println("Error loading file: " + e.getMessage());
        }
    }

    private void start() {
        machine.start();
        try {
            while (machine.isRunning()) Thread.sleep(10);
        } catch (InterruptedException e) {
            machine.stop();
        }
        int pc = machine.getPC();
        Watch hit = machine.getWatchHit();
        if (hit != null) printWatchHit(hit);
        else if (machine.isBreakpoint(pc)) System.out.printf("Hit a breakpoint at 0x%06X%n", pc);
        else System.out.printf("Stopped at PC=0x%06X%n", pc);
    }

    private void step() {
        machine.step();
        System.out.printf("PC=0x%06X%n", machine.getPC());
        Watch hit = machine.getWatchHit();
        if (hit != null) printWatchHit(hit);
    }

    private void toggleBreakpoint(int addr) {
        if (machine.isBreakpoint(addr)) {
            machine.removeBreakpoint(addr);
            System.out.printf("Breakpoint removed at 0x%06X%n", addr);
        } else {
            machine.addBreakpoint(addr);
            System.out.printf("Breakpoint set at 0x%06X%n", addr);
        }
    }

    private void listBreakpoints() {
        if (machine.getBreakpoints().isEmpty()) {
            System.out.println("No breakpoints");
            return;
        }
        System.out.println("Breakpoints:");
        for (int addr : machine.getBreakpoints()) {
            System.out.printf("  0x%06X%n", addr);
        }
    }

    private void clearBreakpoints() {
        machine.clearBreakpoints();
        System.out.println("All breakpoints removed");
    }

    private void toggleWatch(Watch w) {
        if (machine.isWatch(w.getName())) {
            machine.removeWatch(w.getName());
            System.out.println("Watch removed: " + w.getName());
        } else {
            machine.addWatch(w);
            System.out.printf("Watch set: %s = %X%n", w.getName(), w.getValue());
        }
    }

    private void listWatches() {
        if (machine.getWatches().isEmpty()) {
            System.out.println("No watches");
            return;
        }
        System.out.println("Watches:");
        for (Watch w : machine.getWatches()) {
            System.out.printf("  %s = %X%n", w.getName(), w.getValue());
        }
    }

    private void clearWatches() {
        machine.clearWatches();
        System.out.println("All watches removed");
    }

    private void printWatchHit(Watch w) {
        System.out.printf("Watch %s changed: %X -> %X (PC=0x%06X)%n",
                w.getName(), w.getBefore(), w.getAfter(), machine.getPC());
    }

    private void regs() {
        System.out.printf("A  = %06X%n", machine.getA());
        System.out.printf("X  = %06X%n", machine.getX());
        System.out.printf("L  = %06X%n", machine.getL());
        System.out.printf("B  = %06X%n", machine.getB());
        System.out.printf("S  = %06X%n", machine.getS());
        System.out.printf("T  = %06X%n", machine.getT());
        System.out.printf("PC = %06X%n", machine.getPC());
        System.out.printf("SW = %06X%n", machine.getSW());
    }

    // hex dump, 16 bytes per row: address, bytes, ASCII
    private void mem(int addr, int len) {
        if (addr < 0 || addr > Machine.MAX_ADDRESS) {
            throw new IllegalArgumentException(String.format("Address out of range: %X", addr));
        }
        if (len <= 0) throw new IllegalArgumentException("Length must be positive");
        int end = Math.min(addr + len, Machine.MAX_ADDRESS + 1);

        for (int row = addr; row < end; row += 16) {
            StringBuilder hex = new StringBuilder();
            StringBuilder ascii = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                if (i == 8) hex.append(' ');
                if (row + i < end) {
                    int b = machine.getByte(row + i);
                    hex.append(String.format("%02X ", b));
                    ascii.append(b >= 32 && b < 127 ? (char) b : '.');
                } else {
                    hex.append("   ");
                }
            }
            System.out.printf("%06X  %s %s%n", row, hex, ascii);
        }
    }

    private void speed(int value) {
        machine.setSpeed(value);
        System.out.println("Speed: " + machine.getSpeed() + " Hz");
    }

    private void help() {
        System.out.println("load <file>       load an OBJ file");
        System.out.println("start             run the program (Ctrl+C to stop)");
        System.out.println("step              execute one instruction");
        System.out.println("break [addr]      list breakpoints, or toggle one at addr (hex)");
        System.out.println("break clear       remove all breakpoints");
        System.out.println("watch [reg]       list watches, or toggle a register watch (A, X, ..., SW)");
        System.out.println("watch byte <addr> toggle a watch on a memory byte (hex)");
        System.out.println("watch word <addr> toggle a watch on a memory word (hex)");
        System.out.println("watch clear       remove all watches");
        System.out.println("regs              print registers");
        System.out.println("mem <addr> [len]  print memory (addr in hex, len in decimal)");
        System.out.println("speed <hz>        set clock speed");
        System.out.println("help              print this help message");
        System.out.println("quit              exit (Ctrl+C at the prompt also exits)");
    }

    // ==========================================

    // ================= Helpers =================

    private static void require(String[] tokens, int n, String usage) {
        if (tokens.length < n) throw new IllegalArgumentException("Usage: " + usage);
    }

    private static int parseInt(String s, int radix) {
        try {
            return Integer.parseInt(s, radix);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a number: " + s);
        }
    }

    // watch <reg> | watch byte <addr> | watch word <addr>
    private Watch parseWatch(String[] parts) {
        String usage = "watch [<reg> | byte <addr> | word <addr> | clear]";
        String kind = parts[1].toLowerCase();

        if (kind.equals("byte") || kind.equals("word")) {
            require(parts, 3, usage);
            int addr = parseInt(parts[2], 16);
            String name = String.format("%s 0x%06X", kind, addr);
            return kind.equals("byte")
                    ? new Watch(name, () -> machine.getByte(addr))
                    : new Watch(name, () -> machine.getWord(addr));
        }

        String reg = parts[1].toUpperCase();
        IntSupplier source = switch (reg) {
            case "A"  -> machine::getA;
            case "X"  -> machine::getX;
            case "L"  -> machine::getL;
            case "B"  -> machine::getB;
            case "S"  -> machine::getS;
            case "T"  -> machine::getT;
            case "PC" -> machine::getPC;
            case "SW" -> machine::getSW;
            default   -> throw new IllegalArgumentException("Usage: " + usage);
        };
        return new Watch(reg, source);
    }

    // ===========================================
}
