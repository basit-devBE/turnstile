package turnstile.auth;

public final class AuthException extends RuntimeException {
    public enum Reason { INVALID_INPUT, EMAIL_TAKEN, BAD_CREDENTIALS, BAD_TOKEN, TOKEN_EXPIRED, UNKNOWN_USER }

    private final Reason reason;

    public AuthException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
