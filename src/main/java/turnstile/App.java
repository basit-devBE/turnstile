package turnstile;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Map;
import turnstile.auth.AuthRoutes;
import turnstile.auth.AuthService;
import turnstile.auth.PasswordHasher;
import turnstile.auth.TokenService;
import turnstile.auth.UserStore;
import turnstile.config.Config;
import turnstile.http.Response;
import turnstile.http.Router;
import turnstile.log.Log;
import turnstile.time.Ids;

public final class App {
    private static final Log LOG = Log.get(App.class);

    private final Router router;
    private final AuthService auth;

    private App(Router router, AuthService auth) {
        this.router = router;
        this.auth = auth;
    }

    public static App create(Config config, Clock clock, Ids ids) {
        UserStore users = new UserStore();
        AuthService auth = new AuthService(users, new PasswordHasher(config.passwordIterations()), ids, clock);
        TokenService tokens = new TokenService(secret(config), config.tokenTtl(), clock);
        Router router = new Router().get("/health", r -> Response.ok(Map.of("status", "ok", "version", Main.VERSION)));
        new AuthRoutes(auth, tokens).register(router);
        return new App(router, auth);
    }

    private static byte[] secret(Config config) {
        return config.authSecret().map(s -> s.getBytes(StandardCharsets.UTF_8)).orElseGet(() -> {
            LOG.warn("auth.secret is not set; using a random secret, so tokens stop working on restart");
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            return random;
        });
    }

    public Router router() {
        return router;
    }

    public AuthService auth() {
        return auth;
    }
}
