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
| `watch [reg]` | list watches, or toggle a register watch (A, X, L, B, S, T, PC, SW) |
| `watch byte <addr>` | toggle a watch on a memory byte (hex) |
| `watch word <addr>` | toggle a watch on a memory word (hex) |
| `watch clear` | remove all watches |
| `regs`       | print registers                     |
| `mem <addr> [len]` | print memory (addr in hex, len in decimal) |
| `speed <hz>` | set clock speed (default 1000 Hz)   |
| `help`       | list commands                       |
| `quit`       | exit                                |

Ctrl+C while a program runs stops it and returns to the prompt;
Ctrl+C at the prompt exits.

Execution stops when it reaches a breakpoint or when a watched value changes.