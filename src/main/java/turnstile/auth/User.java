package turnstile.auth;

import java.time.Instant;

public record User(String id, String email, String name, Role role, String passwordHash, Instant createdAt) {
    public enum Role { BUYER, HOST }

    public User withPasswordHash(String hash) {
        return new User(id, email, name, role, hash, createdAt);
    }
}
