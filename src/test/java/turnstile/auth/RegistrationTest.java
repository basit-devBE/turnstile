package turnstile.auth;

import static turnstile.testkit.Assert.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import turnstile.testkit.Test;
import turnstile.time.Ids;
import turnstile.time.ManualClock;

public class RegistrationTest {
    private final UserStore store = new UserStore();
    private final ManualClock clock = new ManualClock(Instant.parse("2026-05-05T09:00:00Z"));
    private final AuthService auth = new AuthService(store, new PasswordHasher(1_000), new Ids(new Random(5)), clock);

    private static AuthException.Reason reason(Runnable r) {
        return throwsA(AuthException.class, r::run).reason();
    }

    @Test
    public void registersANormalisedUser() {
        User u = auth.register("  Ama.Mensah@Example.COM ", "long-enough-pw", "  Ama Mensah ", User.Role.BUYER);
        equal("ama.mensah@example.com", u.email());
        equal("Ama Mensah", u.name());
        equal(User.Role.BUYER, u.role());
        equal(clock.instant(), u.createdAt());
        check(u.id().startsWith("usr_"), u.id());
        isFalse(u.passwordHash().contains("long-enough-pw"));
        equal(u, auth.userById(u.id()));
    }

    @Test
    public void emailIsUniqueIgnoringCase() {
        auth.register("kofi@example.com", "long-enough-pw", "Kofi", User.Role.HOST);
        equal(AuthException.Reason.EMAIL_TAKEN,
                reason(() -> auth.register("KOFI@example.com", "another-password", "Kofi 2", User.Role.BUYER)));
        equal(1, store.size());
    }

    @Test
    public void rejectsBadInput() {
        equal(AuthException.Reason.INVALID_INPUT, reason(() -> auth.register("not-an-email", "long-enough-pw", "A", User.Role.BUYER)));
        equal(AuthException.Reason.INVALID_INPUT, reason(() -> auth.register("a@b", "long-enough-pw", "A", User.Role.BUYER)));
        equal(AuthException.Reason.INVALID_INPUT, reason(() -> auth.register(null, "long-enough-pw", "A", User.Role.BUYER)));
        equal(AuthException.Reason.INVALID_INPUT, reason(() -> auth.register("a@b.com", "short", "A", User.Role.BUYER)));
        equal(AuthException.Reason.INVALID_INPUT, reason(() -> auth.register("a@b.com", "x".repeat(129), "A", User.Role.BUYER)));
        equal(AuthException.Reason.INVALID_INPUT, reason(() -> auth.register("a@b.com", "long-enough-pw", "   ", User.Role.BUYER)));
        equal(AuthException.Reason.INVALID_INPUT, reason(() -> auth.register("a@b.com", "long-enough-pw", "A", null)));
        equal(0, store.size());
    }

    @Test
    public void concurrentSignUpsForOneEmailCreateOneAccount() throws Exception {
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> {
                try {
                    auth.register("race@example.com", "long-enough-pw", "Racer", User.Role.BUYER);
                    return true;
                } catch (AuthException e) {
                    return false;
                }
            });
        }
        int created = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (Future<Boolean> f : pool.invokeAll(tasks)) if (f.get()) created++;
        }
        equal(1, created);
        equal(1, store.size());
    }
}
