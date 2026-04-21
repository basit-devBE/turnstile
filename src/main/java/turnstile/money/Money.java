package turnstile.money;

public final class Money {
    private Money() {}

    public static final long MAX_PESEWAS = 1_000_000_000_000L;

    public static long parse(String text) {
        if (text == null || text.isEmpty()) throw new IllegalArgumentException("amount is empty");
        int dot = text.indexOf('.');
        String whole = dot < 0 ? text : text.substring(0, dot);
        String frac = dot < 0 ? "" : text.substring(dot + 1);
        if (whole.isEmpty() || !digits(whole)) throw new IllegalArgumentException("not an amount: " + text);
        if (dot >= 0 && (frac.isEmpty() || !digits(frac))) throw new IllegalArgumentException("not an amount: " + text);
        if (frac.length() > 2) throw new IllegalArgumentException("more than two decimals: " + text);
        if (whole.length() > 13) throw new IllegalArgumentException("amount too large: " + text);
        long cedis = Long.parseLong(whole);
        long pesewas = frac.isEmpty() ? 0 : Long.parseLong(frac.length() == 1 ? frac + "0" : frac);
        long total = Math.addExact(Math.multiplyExact(cedis, 100), pesewas);
        if (total > MAX_PESEWAS) throw new IllegalArgumentException("amount too large: " + text);
        return total;
    }

    public static String format(long pesewas) {
        if (pesewas == Long.MIN_VALUE) throw new IllegalArgumentException("cannot format Long.MIN_VALUE");
        String sign = pesewas < 0 ? "-" : "";
        long abs = Math.abs(pesewas);
        return sign + (abs / 100) + "." + (abs % 100 < 10 ? "0" : "") + (abs % 100);
    }

    public static long requirePositive(long pesewas) {
        if (pesewas <= 0) throw new IllegalArgumentException("amount must be positive: " + pesewas);
        if (pesewas > MAX_PESEWAS) throw new IllegalArgumentException("amount too large: " + pesewas);
        return pesewas;
    }

    private static boolean digits(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }
}
