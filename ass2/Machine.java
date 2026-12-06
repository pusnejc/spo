package ass2;

import java.io.IOException;
import java.io.Reader;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;
import java.util.TreeSet;

public class Machine {

    public static final int MAX_ADDRESS = 1048575;  // 1 MB - 1
    public static final int MAX_DEVICES = 256;
    public static final int WORD_MASK = 0xFFFFFF;
    public static final int BYTE_MASK = 0xFF;
    public static final int NIBBLE_MASK = 0xF;
    public static final int CC_MASK = 0xC0;
    public static final int CC_LT = 0x00;
    public static final int CC_EQ = 0x40;
    public static final int CC_GT = 0x80;
    private int A, X, L, B, S, T, PC, SW;
    private double F;
    private final byte[] memory;
    private final Device[] devices;
    private volatile Timer timer;  // null when not running
    private int speedHz = 1000;
    private int instrAddr;

    private final Set<Integer> breakpoints = new TreeSet<>();   // sorted, easier to print
    private final Map<String, Watch> watches = new LinkedHashMap<>();   // by name, in insertion order
    private Watch watchHit;  // watch changed by the last instruction, null if none

    public Machine() {
        A = X = L = B = S = T = PC = SW = 0;
        F = 0.0;
        memory = new byte[MAX_ADDRESS + 1];
        devices = new Device[MAX_DEVICES];
        devices[0] = new InputDevice(System.in);
        devices[1] = new OutputDevice(System.out);
        devices[2] = new OutputDevice(System.err);
        for (int i = 3; i < MAX_DEVICES; i++) {
            devices[i] = new FileDevice(String.format("%02X.dev", i));
        }
    }

    // ================ Registers ================

    public int getA() { return A; }
    public int getX() { return X; }
    public int getL() { return L; }
    public int getB() { return B; }
    public int getS() { return S; }
    public int getT() { return T; }
    public int getPC() { return PC; }
    public int getSW() { return SW; }
    public double getF() { return F; }

    public void setA(int val) { A = val & WORD_MASK; }
    public void setX(int val) { X = val & WORD_MASK; }
    public void setL(int val) { L = val & WORD_MASK; }
    public void setB(int val) { B = val & WORD_MASK; }
    public void setS(int val) { S = val & WORD_MASK; }
    public void setT(int val) { T = val & WORD_MASK; }
    public void setPC(int val) { PC = val & WORD_MASK; }
    public void setSW(int val) { SW = val & WORD_MASK; }
    public void setF(double val) { F = val; }

    public int getReg(int reg) {
        return switch (reg) {
            case 0 -> getA();
            case 1 -> getX();
            case 2 -> getL();
            case 3 -> getB();
            case 4 -> getS();
            case 5 -> getT();
            case 8 -> getPC();
            case 9 -> getSW();
            case 6 -> throw new IllegalArgumentException("F register returns double, use getF()");
            default -> throw new IllegalArgumentException("Register does not exist: " + reg);
        };
    }

    public void setReg(int reg, int val) {
        switch (reg) {
            case 0 -> setA(val);
            case 1 -> setX(val);
            case 2 -> setL(val);
            case 3 -> setB(val);
            case 4 -> setS(val);
            case 5 -> setT(val);
            case 8 -> setPC(val);
            case 9 -> setSW(val);
            case 6 ->
                throw new IllegalArgumentException("F register takes double, use setF(val)");
            default ->
                throw new IllegalArgumentException("Register does not exist: " + reg);
        }
    }

    private void setCC(int cmp) {
        int cc = cmp < 0 ? CC_LT : cmp == 0 ? CC_EQ : CC_GT;
        SW = (SW & ~CC_MASK) | cc;
    }

    private int getCC() { return SW & CC_MASK; }
    private boolean isLess() { return getCC() == CC_LT; }
    private boolean isEqual() { return getCC() == CC_EQ; }
    private boolean isGreater() { return getCC() == CC_GT; }

    // interprets a 24-bit word as a signed (two's complement) value.
    public static int signed(int val) {
        return (val << 8) >> 8;
    }

    // ===========================================

    // ================= Memory =================

    private static void addrCheck(int addr) {
        if (addr < 0 || addr > MAX_ADDRESS) {
            throw new IllegalArgumentException(String.format("Address out of bounds: 0x%X", addr));
        }
    }

    public int getByte(int addr) {
        addrCheck(addr);
        return memory[addr] & BYTE_MASK;
    }

    public void setByte(int addr, int val) {
        addrCheck(addr);
        memory[addr] = (byte) (val & BYTE_MASK);
    }

    public int getWord(int addr) {
        addrCheck(addr);
        addrCheck(addr + 2);
        return (memory[addr] & BYTE_MASK) << 16 | (memory[addr + 1] & BYTE_MASK) << 8 | (memory[addr + 2] & BYTE_MASK);
    }

    public void setWord(int addr, int val) {
        addrCheck(addr);
        addrCheck(addr + 2);
        memory[addr] = (byte) ((val >>> 16) & BYTE_MASK);
        memory[addr + 1] = (byte) ((val >>> 8) & BYTE_MASK);
        memory[addr + 2] = (byte) (val & BYTE_MASK);
    }

    public double getFloat(int addr) { throw new UnsupportedOperationException("Float not implemented"); }
    public void setFloat(int addr, double val) { throw new UnsupportedOperationException("Float not implemented"); }

    // ==========================================

    // ================= Devices =================

    private static void deviceCheck(int num) {
        if (num < 0 || num >= MAX_DEVICES) {
            throw new IllegalArgumentException("Device does not exist: " + num);
        }
    }

    public Device getDevice(int num) {
        deviceCheck(num);
        return devices[num];
    }

    public void setDevice(int num, Device device) {
        deviceCheck(num);
        devices[num] = device;
    }

    // ===========================================

    // ================= Errors =================

    private void error(String msg) {
        stop();
        System.err.printf("Error at PC=0x%06X: %s%n", instrAddr, msg);
    }

    private void notImplemented(String mnemonic) {
        error("instruction not implemented: " + mnemonic);
    }

    private void invalidOpcode(int opcode) {
        error(String.format("invalid opcode 0x%02X", opcode));
    }

    private void invalidAddressing() {
        error("invalid addressing mode");
    }

    // ==========================================

    // ================ Execution ================

    private int fetch() {
        int pcValue = getPC();
        int nextByte = getByte(pcValue);
        setPC(pcValue + 1);
        return nextByte;
    }

    public void execute() {
        instrAddr = getPC();

        int fstByte = fetch();

        if (execF1(fstByte)) return;

        int sndByte = fetch();

        if (execF2(fstByte, sndByte)) return;

        int opcode = fstByte & 0xFC;
        int ni = fstByte & 0x03;

        boolean x = (sndByte & 0x80) != 0;
        boolean b = (sndByte & 0x40) != 0;
        boolean p = (sndByte & 0x20) != 0;
        boolean e = (sndByte & 0x10) != 0;
        int thrdByte = fetch();

        int addr;
        if (ni == 0) {
            // old SIC: 15-bit address, only x allowed
            addr = ((sndByte & 0x7F) << 8) | thrdByte;
        } else if (e) {
            // format 4: 20-bit absolute address
            if (b || p) { invalidAddressing(); return; }
            addr = ((sndByte & 0x0F) << 16) | (thrdByte << 8) | fetch();
        } else {
            // format 3: 12-bit offset
            int offset = ((sndByte & 0x0F) << 8) | thrdByte;
            if (b && p)     { invalidAddressing(); return; }
            else if (p)     addr = getPC() + ((offset << 20) >> 20);   // signed 12-bit
            else if (b)     addr = getB() + offset;                    // unsigned
            else            addr = offset;                             // absolute
        }
        if (x) {
            if (ni == 1 || ni == 2) { invalidAddressing(); return; }  // no indexing with # or @
            addr += getX();
        }

        if (!execSICF3F4(opcode, ni, addr)) invalidOpcode(fstByte);
    }

    private boolean execF1(int opcode) {
        switch (opcode) {
            case Opcode.FIX, Opcode.FLOAT, Opcode.NORM,
                Opcode.SIO, Opcode.HIO, Opcode.TIO -> notImplemented(Opcode.mnemonic(opcode));
            default -> { return false; }
        }
        return true;
    }

    private boolean execF2(int opcode, int operand) {
        int r1 = (operand >>> 4) & NIBBLE_MASK;
        int r2 = operand & NIBBLE_MASK;
        switch (opcode) {
            case Opcode.ADDR   -> setReg(r2, getReg(r2) + getReg(r1));
            case Opcode.CLEAR  -> setReg(r1, 0);
            case Opcode.COMPR  -> setCC(Integer.compare(signed(getReg(r1)), signed(getReg(r2))));
            case Opcode.DIVR   -> {
                int divisor = signed(getReg(r1));
                if (divisor == 0) {
                    error("division by zero");
                } else {
                    setReg(r2, signed(getReg(r2)) / divisor);
                }
            }
            case Opcode.MULR   -> setReg(r2, getReg(r2) * getReg(r1));
            case Opcode.RMO    -> setReg(r2, getReg(r1));
            case Opcode.SHIFTL -> {
                int n = r2 + 1;
                int val = getReg(r1);
                setReg(r1, (val << n) | (val >>> (24 - n)));
            }
            case Opcode.SHIFTR -> {
                int n = r2 + 1;
                int val = signed(getReg(r1));
                setReg(r1, val >> n);
            }
            case Opcode.SUBR   -> setReg(r2, getReg(r2) - getReg(r1));
            case Opcode.SVC    -> notImplemented(Opcode.mnemonic(opcode));
            case Opcode.TIXR   -> {
                int newX = getX() + 1;
                setX(newX);
                setCC(Integer.compare(signed(newX), signed(getReg(r1))));
            }
            default -> { return false; }
        }
        return true;
    }

    // final address to read from / store to / jump to
    private int operandAddress(int ni, int addr) {
        return ni == 2 ? getWord(addr) : addr;    // indirect: one more lookup
    }

    // word operand (LDA, ADD, COMP, ...)
    private int operandWord(int ni, int addr) {
        return ni == 1 ? addr : getWord(operandAddress(ni, addr));
    }

    // byte operand (LDCH, RD, WD, TD)
    private int operandByte(int ni, int addr) {
        return ni == 1 ? addr & BYTE_MASK : getByte(operandAddress(ni, addr));
    }

    private boolean execSICF3F4(int opcode, int ni, int operand) {
        switch (opcode) {
            case Opcode.ADD  -> setA(getA() + operandWord(ni, operand));
            case Opcode.AND  -> setA(getA() & operandWord(ni, operand));
            case Opcode.COMP -> setCC(Integer.compare(signed(getA()), signed(operandWord(ni, operand))));
            case Opcode.DIV  -> {
                int divisor = signed(operandWord(ni, operand));
                if (divisor == 0) {
                    error("division by zero");
                } else {
                    setA(signed(getA()) / divisor);
                }
            }
            case Opcode.J    -> setPC(operandAddress(ni, operand));
            case Opcode.JEQ  -> {
                if (isEqual()) {
                    setPC(operandAddress(ni, operand));
                }
            }
            case Opcode.JGT  -> {
                if (isGreater()) {
                    setPC(operandAddress(ni, operand));
                }
            }
            case Opcode.JLT  -> {
                if (isLess()) {
                    setPC(operandAddress(ni, operand));
                }
            }
            case Opcode.JSUB -> {
                setL(getPC());
                setPC(operandAddress(ni, operand));
            }
            case Opcode.LDA  -> setA(operandWord(ni, operand));
            case Opcode.LDB  -> setB(operandWord(ni, operand));
            case Opcode.LDCH -> setA((getA() & ~BYTE_MASK) | operandByte(ni, operand));
            case Opcode.LDL  -> setL(operandWord(ni, operand));
            case Opcode.LDS  -> setS(operandWord(ni, operand));
            case Opcode.LDT  -> setT(operandWord(ni, operand));
            case Opcode.LDX  -> setX(operandWord(ni, operand));
            case Opcode.MUL  -> setA(getA() * operandWord(ni, operand));
            case Opcode.OR   -> setA(getA() | operandWord(ni, operand));
            case Opcode.RD   -> setA((getA() & ~BYTE_MASK) | (getDevice(operandByte(ni, operand)).read() & BYTE_MASK));
            case Opcode.RSUB -> setPC(getL());
            case Opcode.STA  -> setWord(operandAddress(ni, operand), getA());
            case Opcode.STB  -> setWord(operandAddress(ni, operand), getB());
            case Opcode.STCH -> setByte(operandAddress(ni, operand), getA());
            case Opcode.STL  -> setWord(operandAddress(ni, operand), getL());
            case Opcode.STS  -> setWord(operandAddress(ni, operand), getS());
            case Opcode.STSW -> setWord(operandAddress(ni, operand), getSW());
            case Opcode.STT  -> setWord(operandAddress(ni, operand), getT());
            case Opcode.STX  -> setWord(operandAddress(ni, operand), getX());
            case Opcode.SUB  -> setA(getA() - operandWord(ni, operand));
            case Opcode.TD   -> setCC(getDevice(operandByte(ni, operand)).test() ? -1 : 0);
            case Opcode.TIX  -> {
                setX(getX() + 1);
                setCC(Integer.compare(signed(getX()), signed(operandWord(ni, operand))));
            }
            case Opcode.WD   -> getDevice(operandByte(ni, operand)).write((byte) getA());
            case Opcode.ADDF, Opcode.COMPF, Opcode.DIVF, Opcode.LDF,
                 Opcode.MULF, Opcode.STF, Opcode.SUBF,
                 Opcode.LPS, Opcode.SSK, Opcode.STI -> notImplemented(Opcode.mnemonic(opcode));
            default -> { return false; }
        }
        return true;
    }

    // ===========================================

    // ================== Clock ==================

    public void step() {
        watchHit = null;
        for (Watch w : watches.values()) w.snapshot();
        try {
            execute();
        } catch (IllegalArgumentException e) {   // e.g. address out of bounds
            error(e.getMessage());
            return;
        }
        for (Watch w : watches.values()) {
            if (w.changed() && watchHit == null) watchHit = w;
        }
        // stop on halt, breakpoint or changed watch
        if (getPC() == instrAddr || isBreakpoint(getPC()) || watchHit != null) stop();
    }

    public void start() {
        if (isRunning()) return;
        long period = speedHz <= 1000 ? 1000L / speedHz : 1L;
        int perTick = speedHz <= 1000 ? 1 : speedHz / 1000;

        timer = new Timer(true);
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                for (int i = 0; i < perTick && isRunning(); i++) {
                    step();
                }
            }
        }, 0, period);
    }

    public void stop() {
        Timer t = timer;
        if (t != null) {
            timer = null;
            t.cancel();
        }
    }

    public boolean isRunning() {
        return timer != null;
    }

    public int getSpeed() {
        return speedHz;
    }

    public void setSpeed(int speedHz) {
        if (speedHz <= 0) {
            System.err.println("Speed must be positive");
            return;
        }
        this.speedHz = speedHz;
        if (isRunning()) {
            stop();
            start();
        }
    }

    // ===========================================

    // ================= Loader =================

    public boolean loadSection(Reader r) {
        stop();
        try {
            while (true) {
                int recordType = r.read();
                switch (recordType) {
                    case -1  -> { return false; }
                    case 'H' -> {
                        Utils.readString(r, 6); // program name
                        Utils.readWord(r);  // load address
                        Utils.readWord(r);  // program length
                        Utils.skipLine(r);
                    }
                    case 'T' -> {
                        int addr = Utils.readWord(r);
                        int len = Utils.readByte(r);
                        for (int i = 0; i < len; i++) {
                            setByte(addr + i, Utils.readByte(r));
                        }
                        Utils.skipLine(r);
                    }
                    case 'E' -> {
                        setPC(Utils.readWord(r));  // execution start address
                        Utils.skipLine(r);
                        return true;
                    }
                    case '\r', '\n' -> { }
                    default  -> Utils.skipLine(r);  // M, D, R
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Load error: " + e.getMessage());
            return false;
        }
    }

    // ===========================================

    // =============== Breakpoints ===============

    public void addBreakpoint(int addr) {
        addrCheck(addr);
        breakpoints.add(addr);
    }

    public boolean removeBreakpoint(int addr) {
        return breakpoints.remove(addr);
    }

    public void clearBreakpoints() {
        breakpoints.clear();
    }

    public boolean isBreakpoint(int addr) {
        return breakpoints.contains(addr);
    }

    public Set<Integer> getBreakpoints() {
        return Collections.unmodifiableSet(breakpoints);
    }

    // ===========================================

    // ================= Watches =================

    public void addWatch(Watch w) {
        w.snapshot();  // reads the value once, throws if the address is invalid
        watches.put(w.getName(), w);
    }

    public boolean removeWatch(String name) {
        return watches.remove(name) != null;
    }

    public void clearWatches() {
        watches.clear();
    }

    public boolean isWatch(String name) {
        return watches.containsKey(name);
    }

    public Collection<Watch> getWatches() {
        return Collections.unmodifiableCollection(watches.values());
    }

    public Watch getWatchHit() {
        return watchHit;
    }

    // ===========================================
}
