package turnstile.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import turnstile.json.Json;
import turnstile.json.JsonException;

public final class TokenService {
    private static final String HEADER = b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
    public static final int MIN_SECRET_BYTES = 32;

    public record Claims(String userId, User.Role role, Instant issuedAt, Instant expiresAt) {}

    public record Issued(String token, Instant expiresAt) {}

    private final byte[] secret;
    private final Duration ttl;
    private final Clock clock;

    public TokenService(byte[] secret, Duration ttl, Clock clock) {
        if (secret.length < MIN_SECRET_BYTES) throw new IllegalArgumentException("token secret must be at least " + MIN_SECRET_BYTES + " bytes");
        this.secret = secret.clone();
        this.ttl = ttl;
        this.clock = clock;
    }

    public Issued issue(User user) {
        Instant now = clock.instant();
        Instant exp = now.plus(ttl);
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", user.id());
        claims.put("role", user.role().name());
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", exp.getEpochSecond());
        String payload = b64(Json.write(claims).getBytes(StandardCharsets.UTF_8));
        String signingInput = HEADER + "." + payload;
        return new Issued(signingInput + "." + b64(sign(signingInput)), Instant.ofEpochSecond(exp.getEpochSecond()));
    }

    public Claims verify(String token) {
        if (token == null) throw bad("missing token");
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || !parts[0].equals(HEADER)) throw bad("malformed token");
        byte[] given;
        try {
            given = Base64.getUrlDecoder().decode(parts[2]);
        } catch (IllegalArgumentException e) {
            throw bad("malformed token");
        }
        if (!MessageDigest.isEqual(given, sign(parts[0] + "." + parts[1]))) throw bad("bad signature");
        Map<String, Object> claims;
        try {
            claims = Json.parseObject(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException | JsonException e) {
            throw bad("malformed claims");
        }
        if (!(claims.get("sub") instanceof String sub) || !(claims.get("role") instanceof String role)
                || !(claims.get("iat") instanceof Long iat) || !(claims.get("exp") instanceof Long exp)) {
            throw bad("malformed claims");
        }
        Instant expiresAt = Instant.ofEpochSecond(exp);
        if (!clock.instant().isBefore(expiresAt)) {
            throw new AuthException(AuthException.Reason.TOKEN_EXPIRED, "token expired");
        }
        User.Role parsedRole;
        try {
            parsedRole = User.Role.valueOf(role);
        } catch (IllegalArgumentException e) {
            throw bad("malformed claims");
        }
        return new Claims(sub, parsedRole, Instant.ofEpochSecond(iat), expiresAt);
    }

    private byte[] sign(String input) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(input.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static AuthException bad(String message) {
        return new AuthException(AuthException.Reason.BAD_TOKEN, message);
    }
}
