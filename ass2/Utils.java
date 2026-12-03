package ass2;

import java.io.Reader;
import java.io.IOException;

public final class Utils {
    private Utils() {}

    public static String readString(Reader r, int len) throws IOException {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            int c = r.read();
            if (c == -1) throw new IOException("Unexpected end of file");
            sb.append((char) c);
        }
        return sb.toString();
    }

    public static int readByte(Reader r) throws IOException {
        return readHex(r, 2);
    }

    public static int readWord(Reader r) throws IOException {
        return readHex(r, 6);
    }

    private static int readHex(Reader r, int len) throws IOException {
        int result = 0;
        for (char c : readString(r, len).toCharArray()) {
            int h = Character.digit(c, 16);
            if (h < 0) throw new NumberFormatException("Invalid hex digit: '" + c + "'");
            result = (result << 4) | h;
        }
        return result;
    }

    public static void skipLine(Reader r) throws IOException {
        while (true) {
            int c = r.read();
            if (c == -1 || c == '\n') return;
        }
    }
}
