package ass2;

import java.io.Reader;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;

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
                    case "regs"  -> regs();
                    case "speed" -> {
                        require(parts, 2, "speed <hz>");
                        speed(parseInt(parts[1]));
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
        System.out.printf("Stopped at PC=0x%06X%n", machine.getPC());
    }

    private void step() {
        machine.step();
        System.out.printf("PC=0x%06X%n", machine.getPC());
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

    private void speed(int value) {
        machine.setSpeed(value);
        System.out.println("Speed: " + machine.getSpeed() + " Hz");
    }

    private void help() {
        System.out.println("load <file>   load an OBJ file");
        System.out.println("start         run the program (Ctrl+C to stop)");
        System.out.println("step          execute one instruction");
        System.out.println("regs          print registers");
        System.out.println("speed <hz>    set clock speed");
        System.out.println("help          print this help message");
        System.out.println("quit          exit (Ctrl+C at the prompt also exits)");
    }

    // ==========================================

    // ================= Helpers =================

    private static void require(String[] tokens, int n, String usage) {
        if (tokens.length < n) throw new IllegalArgumentException("Usage: " + usage);
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a number: " + s);
        }
    }

    // ===========================================
}
