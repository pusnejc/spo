package ass2;

public class Main {
    public static void main(String[] args) {
        Machine machine = new Machine();
        Cli cli = new Cli(machine);
        if (args.length > 0) cli.load(args[0]);
        cli.run();
    }
}
