package turnstile.auth;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import turnstile.http.ApiException;
import turnstile.http.Request;
import turnstile.http.Response;
import turnstile.http.Router;

public final class AuthRoutes {
    private final AuthService auth;
    private final TokenService tokens;

    public AuthRoutes(AuthService auth, TokenService tokens) {
        this.auth = auth;
        this.tokens = tokens;
    }

    public void register(Router router) {
        router.post("/auth/register", this::signUp);
        router.post("/auth/login", this::login);
        router.get("/me", this::me);
    }

    public User currentUser(Request r) {
        String header = r.header("Authorization").orElse("");
        if (!header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new ApiException(401, "unauthorized", "a bearer token is required");
        }
        return call(() -> auth.authenticate(header.substring(7).strip(), tokens));
    }

    private Response signUp(Request r) {
        Map<String, Object> body = r.json();
        String roleText = optionalString(body, "role", "BUYER");
        User.Role role;
        try {
            role = User.Role.valueOf(roleText.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.unprocessable("invalid_input", "role must be BUYER or HOST");
        }
        User u = call(() -> auth.register(string(body, "email"), string(body, "password"), string(body, "name"), role));
        return Response.created(view(u));
    }

    private Response login(Request r) {
        Map<String, Object> body = r.json();
        TokenService.Issued issued = call(() -> auth.login(string(body, "email"), string(body, "password"), tokens));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", issued.token());
        out.put("token_type", "Bearer");
        out.put("expires_at", issued.expiresAt().toString());
        return Response.ok(out);
    }

    private Response me(Request r) {
        return Response.ok(view(currentUser(r)));
    }

    private static Map<String, Object> view(User u) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", u.id());
        out.put("email", u.email());
        out.put("name", u.name());
        out.put("role", u.role().name());
        out.put("created_at", u.createdAt().toString());
        return out;
    }

    private static String string(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null) throw ApiException.unprocessable("invalid_input", key + " is required");
        if (!(v instanceof String s)) throw ApiException.unprocessable("invalid_input", key + " must be a string");
        return s;
    }

    private static String optionalString(Map<String, Object> body, String key, String fallback) {
        return body.containsKey(key) ? string(body, key) : fallback;
    }

    private interface Call<T> {
        T run();
    }

    private static <T> T call(Call<T> c) {
        try {
            return c.run();
        } catch (AuthException e) {
            throw switch (e.reason()) {
                case INVALID_INPUT -> ApiException.unprocessable("invalid_input", e.getMessage());
                case EMAIL_TAKEN -> ApiException.conflict("email_taken", e.getMessage());
                case BAD_CREDENTIALS -> new ApiException(401, "bad_credentials", e.getMessage());
                case TOKEN_EXPIRED -> new ApiException(401, "token_expired", e.getMessage());
                case BAD_TOKEN, UNKNOWN_USER -> new ApiException(401, "unauthorized", e.getMessage());
            };
        }
    }
}
