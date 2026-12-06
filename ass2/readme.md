# SIC/XE simulator

## Running

    ./run.sh [program.obj]

The script compiles the sources into `out/` and starts the simulator.
If an OBJ file is given, it is loaded at startup.

## Commands

| Command      | Description                         |
|--------------|-------------------------------------|
| `load <file>`| load an OBJ file                    |
| `start`      | run the program (Ctrl+C to stop)    |
| `step`       | execute one instruction             |
| `break [addr]` | list breakpoints, or toggle one at addr (hex) |
| `break clear` | remove all breakpoints |
| `regs`       | print registers                     |
| `mem <addr> [len]` | print memory (addr in hex, len in decimal) |
| `speed <hz>` | set clock speed (default 1000 Hz)   |
| `help`       | list commands                       |
| `quit`       | exit                                |

Ctrl+C while a program runs stops it and returns to the prompt;
Ctrl+C at the prompt exits.