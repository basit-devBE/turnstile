package turnstile.auth;

import static turnstile.testkit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Random;
import turnstile.testkit.Test;
import turnstile.time.Ids;
import turnstile.time.ManualClock;

public class LoginTest {
    private static final byte[] SECRET = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.US_ASCII);

    private final ManualClock clock = new ManualClock(Instant.parse("2026-05-07T18:00:00Z"));
    private final UserStore store = new UserStore();
    private final AuthService auth = new AuthService(store, new PasswordHasher(1_000), new Ids(new Random(8)), clock);
    private final TokenService tokens = new TokenService(SECRET, Duration.ofHours(1), clock);

    private User ama() {
        return auth.register("ama@example.com", "long-enough-pw", "Ama", User.Role.HOST);
    }

    private static AuthException.Reason reason(Runnable r) {
        return throwsA(AuthException.class, r::run).reason();
    }

    @Test
    public void loginIssuesATokenThatAuthenticates() {
        User ama = ama();
        TokenService.Issued issued = auth.login(" AMA@example.com", "long-enough-pw", tokens);
        equal(Instant.parse("2026-05-07T19:00:00Z"), issued.expiresAt());
        equal(ama, auth.authenticate(issued.token(), tokens));
        TokenService.Claims claims = tokens.verify(issued.token());
        equal(ama.id(), claims.userId());
        equal(User.Role.HOST, claims.role());
    }

    @Test
    public void wrongPasswordAndUnknownEmailLookTheSame() {
        ama();
        AuthException wrong = throwsA(AuthException.class, () -> auth.login("ama@example.com", "wrong-password", tokens));
        AuthException unknown = throwsA(AuthException.class, () -> auth.login("kofi@example.com", "long-enough-pw", tokens));
        equal(AuthException.Reason.BAD_CREDENTIALS, wrong.reason());
        equal(wrong.reason(), unknown.reason());
        equal(wrong.getMessage(), unknown.getMessage());
        equal(AuthException.Reason.BAD_CREDENTIALS, reason(() -> auth.login(null, null, tokens)));
    }

    @Test
    public void tokensExpire() {
        ama();
        String token = auth.login("ama@example.com", "long-enough-pw", tokens).token();
        clock.advance(Duration.ofMinutes(59));
        auth.authenticate(token, tokens);
        clock.advance(Duration.ofMinutes(1));
        equal(AuthException.Reason.TOKEN_EXPIRED, reason(() -> auth.authenticate(token, tokens)));
    }

    @Test
    public void tamperedTokensAreRefused() {
        ama();
        String token = auth.login("ama@example.com", "long-enough-pw", tokens).token();
        String[] parts = token.split("\\.");
        String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        String forged = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(claims.replace("\"HOST\"", "\"BUYER\"").getBytes(StandardCharsets.UTF_8));
        isFalse(forged.equals(parts[1]));
        equal(AuthException.Reason.BAD_TOKEN, reason(() -> tokens.verify(parts[0] + "." + forged + "." + parts[2])));
        equal(AuthException.Reason.BAD_TOKEN, reason(() -> tokens.verify(token + "x")));
        equal(AuthException.Reason.BAD_TOKEN, reason(() -> tokens.verify("a.b")));
        equal(AuthException.Reason.BAD_TOKEN, reason(() -> tokens.verify(null)));
        byte[] otherSecret = "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.US_ASCII);
        TokenService other = new TokenService(otherSecret, Duration.ofHours(1), clock);
        equal(AuthException.Reason.BAD_TOKEN, reason(() -> other.verify(token)));
    }

    @Test
    public void tokenForADeletedAccountIsRefused() {
        User ghost = new User("usr_ghost", "ghost@example.com", "Ghost", User.Role.BUYER, "x", clock.instant());
        String token = tokens.issue(ghost).token();
        equal(AuthException.Reason.BAD_TOKEN, reason(() -> auth.authenticate(token, tokens)));
    }

    @Test
    public void shortSecretsAreRefused() {
        throwsA(IllegalArgumentException.class, () -> new TokenService(new byte[16], Duration.ofHours(1), clock));
    }

    @Test
    public void loginUpgradesAnOldHash() {
        UserStore oldStore = new UserStore();
        AuthService old = new AuthService(oldStore, new PasswordHasher(500), new Ids(new Random(1)), clock);
        User u = old.register("old@example.com", "long-enough-pw", "Old", User.Role.BUYER);
        AuthService upgraded = new AuthService(oldStore, new PasswordHasher(1_000), new Ids(new Random(2)), clock);
        upgraded.login("old@example.com", "long-enough-pw", tokens);
        contains(oldStore.byId(u.id()).orElseThrow().passwordHash(), "$1000$");
    }
}
