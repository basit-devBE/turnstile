package turnstile.auth;

import static turnstile.testkit.Assert.*;

import turnstile.testkit.Test;

public class PasswordHasherTest {
    private final PasswordHasher hasher = new PasswordHasher(1_000);

    @Test
    public void verifiesTheRightPasswordOnly() {
        String stored = hasher.hash("correct horse battery");
        isTrue(hasher.verify("correct horse battery", stored));
        isFalse(hasher.verify("correct horse batterY", stored));
        isFalse(hasher.verify("", stored));
    }

    @Test
    public void saltsEveryHash() {
        String a = hasher.hash("same password");
        String b = hasher.hash("same password");
        isFalse(a.equals(b));
        isTrue(hasher.verify("same password", a) && hasher.verify("same password", b));
    }

    @Test
    public void storedFormatNamesAlgorithmAndIterations() {
        String stored = hasher.hash("pw-1234567");
        check(stored.matches("pbkdf2_sha256\\$1000\\$[A-Za-z0-9+/]+\\$[A-Za-z0-9+/]+"), stored);
    }

    @Test
    public void malformedStoredValuesNeverVerify() {
        for (String bad : new String[] {"", "plain", "md5$1$a$b", "pbkdf2_sha256$x$a$b", "pbkdf2_sha256$10$!!$??"}) {
            isFalse(hasher.verify("anything", bad));
        }
    }

    @Test
    public void oldIterationCountsAskForARehash() {
        String old = new PasswordHasher(500).hash("pw-1234567");
        isTrue(hasher.needsRehash(old));
        isFalse(hasher.needsRehash(hasher.hash("pw-1234567")));
        isTrue(hasher.verify("pw-1234567", old));
    }
}
