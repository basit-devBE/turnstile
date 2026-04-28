package turnstile.time;

import java.security.SecureRandom;
import java.util.Random;

public final class Ids {
    private static final char[] ALPHABET = "0123456789abcdefghjkmnpqrstvwxyz".toCharArray();

    private final Random random;

    public Ids(Random random) {
        this.random = random;
    }

    public static Ids secure() {
        return new Ids(new SecureRandom());
    }

    public String next(String prefix) {
        char[] out = new char[16];
        for (int i = 0; i < out.length; i++) out[i] = ALPHABET[random.nextInt(ALPHABET.length)];
        return prefix + "_" + new String(out);
    }

    public String code(int length) {
        char[] out = new char[length];
        for (int i = 0; i < length; i++) out[i] = Character.toUpperCase(ALPHABET[random.nextInt(ALPHABET.length)]);
        return new String(out);
    }
}
