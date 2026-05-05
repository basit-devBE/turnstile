package turnstile.auth;

import java.time.Clock;
import java.util.Locale;
import java.util.regex.Pattern;
import turnstile.time.Ids;

public final class AuthService {
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    public static final int MIN_PASSWORD = 10;
    public static final int MAX_PASSWORD = 128;

    private final UserStore users;
    private final PasswordHasher hasher;
    private final Ids ids;
    private final Clock clock;

    public AuthService(UserStore users, PasswordHasher hasher, Ids ids, Clock clock) {
        this.users = users;
        this.hasher = hasher;
        this.ids = ids;
        this.clock = clock;
    }

    public User register(String email, String password, String name, User.Role role) {
        String normalized = normalizeEmail(email);
        if (normalized == null || !EMAIL.matcher(normalized).matches() || normalized.length() > 254) {
            throw invalid("email is not valid");
        }
        if (password == null || password.length() < MIN_PASSWORD) {
            throw invalid("password must be at least " + MIN_PASSWORD + " characters");
        }
        if (password.length() > MAX_PASSWORD) throw invalid("password must be at most " + MAX_PASSWORD + " characters");
        String trimmedName = name == null ? "" : name.strip();
        if (trimmedName.isEmpty() || trimmedName.length() > 100) throw invalid("name must be 1 to 100 characters");
        if (role == null) throw invalid("role is required");
        User user = new User(ids.next("usr"), normalized, trimmedName, role, hasher.hash(password), clock.instant());
        return users.add(user);
    }

    public User userById(String id) {
        return users.byId(id).orElseThrow(() -> new AuthException(AuthException.Reason.UNKNOWN_USER, "no such user"));
    }

    static String normalizeEmail(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    private static AuthException invalid(String message) {
        return new AuthException(AuthException.Reason.INVALID_INPUT, message);
    }
}
