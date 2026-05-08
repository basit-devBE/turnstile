package turnstile.config;

import static turnstile.testkit.Assert.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import turnstile.testkit.TempDir;
import turnstile.testkit.Test;

public class ConfigTest {
    @Test
    public void defaultsAreUsable() {
        Config c = Config.defaults();
        equal(8080, c.httpPort());
        equal(Duration.ofMinutes(10), c.holdTtl());
        equal(Path.of("data"), c.dataDir());
    }

    @Test
    public void fileThenEnvThenArgsEachOverrideTheLast() throws IOException {
        try (TempDir tmp = new TempDir()) {
            Path file = tmp.resolve("turnstile.properties");
            Files.writeString(file, "http.port=9000\nhold.ttl.seconds=60\ndata.dir=/var/turnstile\n");
            Config c = Config.load(file, Map.of("TURNSTILE_HTTP_PORT", "9100", "PATH", "/bin"),
                    new String[] {"--hold.ttl.seconds=30"});
            equal(9100, c.httpPort());
            equal(Duration.ofSeconds(30), c.holdTtl());
            equal(Path.of("/var/turnstile"), c.dataDir());
        }
    }

    @Test
    public void missingFileFallsBackToDefaults() {
        Config c = Config.load(Path.of("does-not-exist.properties"), Map.of(), new String[0]);
        equal(8080, c.httpPort());
    }

    @Test
    public void badValuesAreRefused() {
        throwsA(IllegalArgumentException.class, () -> Config.load(null, Map.of(), new String[] {"--http.port=abc"}));
        throwsA(IllegalArgumentException.class, () -> Config.load(null, Map.of(), new String[] {"--http.port=70000"}));
        throwsA(IllegalArgumentException.class, () -> Config.load(null, Map.of(), new String[] {"--hold.ttl.seconds=0"}));
        throwsA(IllegalArgumentException.class, () -> Config.load(null, Map.of(), new String[] {"--http.port"}));
        throwsA(IllegalArgumentException.class, () -> Config.load(null, Map.of(), new String[] {"--auth.secret=too-short"}));
    }

    @Test
    public void authSecretIsOptionalAndNeverPrinted() {
        isTrue(Config.defaults().authSecret().isEmpty());
        Config c = Config.load(null, Map.of("TURNSTILE_AUTH_SECRET", "x".repeat(40)), new String[0]);
        equal("x".repeat(40), c.authSecret().orElseThrow());
        equal("(set)", c.asMap().get("auth.secret"));
        equal(Duration.ofHours(1), c.tokenTtl());
    }
}
