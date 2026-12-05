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

    private static void require(String[] tokens, int n, String usage) {
        if (tokens.length < n) throw new IllegalArgumentException("Usage: " + usage);
    }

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
                    case "load" -> {
                        require(parts, 2, "load <file>");
                        load(parts[1]);
                    }
                    case "start" -> start();
                    case "quit" -> { return; }
                    default -> System.err.println("Unknown command: " + parts[0]);
                }
            } catch (IllegalArgumentException e) {
                System.err.println(e.getMessage());
            }
        }
    }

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
}
