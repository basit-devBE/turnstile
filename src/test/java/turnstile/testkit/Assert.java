package turnstile.testkit;

import java.util.Objects;

public final class Assert {
    private Assert() {}

    public static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void equal(Object expected, Object actual) {
        equal(expected, actual, null);
    }

    public static void equal(Object expected, Object actual, String what) {
        if (!Objects.equals(expected, actual)) {
            String prefix = what == null ? "" : what + ": ";
            throw new AssertionError(prefix + "expected <" + expected + "> but was <" + actual + ">");
        }
    }

    public static void equal(long expected, long actual) {
        equal(expected, actual, null);
    }

    public static void equal(long expected, long actual, String what) {
        if (expected != actual) {
            String prefix = what == null ? "" : what + ": ";
            throw new AssertionError(prefix + "expected <" + expected + "> but was <" + actual + ">");
        }
    }

    public static void isTrue(boolean condition) {
        check(condition, "expected true");
    }

    public static void isFalse(boolean condition) {
        check(!condition, "expected false");
    }

    public static void notNull(Object value) {
        check(value != null, "expected a value but was null");
    }

    public static void fail(String message) {
        throw new AssertionError(message);
    }

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Exception;
    }

    public static <T extends Throwable> T throwsA(Class<T> type, ThrowingRunnable body) {
        try {
            body.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) return type.cast(t);
            throw new AssertionError("expected " + type.getSimpleName() + " but got " + t, t);
        }
        throw new AssertionError("expected " + type.getSimpleName() + " but nothing was thrown");
    }

    public static void contains(String haystack, String needle) {
        check(haystack != null && haystack.contains(needle),
                "expected <" + haystack + "> to contain <" + needle + ">");
    }
}
