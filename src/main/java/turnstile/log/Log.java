package turnstile.log;

import java.io.PrintStream;
import java.time.Clock;
import java.time.Instant;

public final class Log {
    public enum Level { DEBUG, INFO, WARN, ERROR }

    private static volatile Level threshold = Level.INFO;
    private static volatile PrintStream out = System.err;
    private static volatile Clock clock = Clock.systemUTC();

    private final String name;

    private Log(String name) {
        this.name = name;
    }

    public static Log get(Class<?> type) {
        return new Log(type.getSimpleName());
    }

    public static void setLevel(String level) {
        threshold = Level.valueOf(level.toUpperCase());
    }

    public static void setOutput(PrintStream stream, Clock c) {
        out = stream;
        clock = c;
    }

    public void debug(String msg, Object... kv) {
        write(Level.DEBUG, msg, kv);
    }

    public void info(String msg, Object... kv) {
        write(Level.INFO, msg, kv);
    }

    public void warn(String msg, Object... kv) {
        write(Level.WARN, msg, kv);
    }

    public void error(String msg, Object... kv) {
        write(Level.ERROR, msg, kv);
    }

    private void write(Level level, String msg, Object[] kv) {
        if (level.ordinal() < threshold.ordinal()) return;
        if (kv.length % 2 != 0) throw new IllegalArgumentException("key-value pairs expected");
        StringBuilder sb = new StringBuilder(96);
        sb.append("ts=").append(Instant.now(clock))
                .append(" level=").append(level.name().toLowerCase())
                .append(" logger=").append(name)
                .append(" msg=").append(quote(msg));
        for (int i = 0; i < kv.length; i += 2) {
            sb.append(' ').append(kv[i]).append('=').append(quote(String.valueOf(kv[i + 1])));
        }
        out.println(sb);
    }

    static String quote(String s) {
        boolean plain = !s.isEmpty();
        for (int i = 0; i < s.length() && plain; i++) {
            char c = s.charAt(i);
            plain = c > ' ' && c != '"' && c != '=' && c != '\\';
        }
        if (plain) return s;
        StringBuilder sb = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                default -> sb.append(c);
            }
        }
        return sb.append('"').toString();
    }
}
