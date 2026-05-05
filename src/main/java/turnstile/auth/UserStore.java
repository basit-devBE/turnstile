package turnstile.auth;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class UserStore {
    private final ConcurrentMap<String, User> byEmail = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, User> byId = new ConcurrentHashMap<>();

    public synchronized User add(User user) {
        if (byEmail.containsKey(user.email())) {
            throw new AuthException(AuthException.Reason.EMAIL_TAKEN, "an account with this email already exists");
        }
        byEmail.put(user.email(), user);
        byId.put(user.id(), user);
        return user;
    }

    public synchronized void replace(User user) {
        if (!byId.containsKey(user.id())) throw new AuthException(AuthException.Reason.UNKNOWN_USER, "no such user");
        byEmail.put(user.email(), user);
        byId.put(user.id(), user);
    }

    public Optional<User> byEmail(String normalizedEmail) {
        return Optional.ofNullable(byEmail.get(normalizedEmail));
    }

    public Optional<User> byId(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    public int size() {
        return byId.size();
    }
}
