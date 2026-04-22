package turnstile.config;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

public final class Config {
    private static final Map<String, String> DEFAULTS = Map.of(
            "http.port", "8080",
            "http.host", "127.0.0.1",
            "data.dir", "data",
            "hold.ttl.seconds", "600",
            "log.level", "info");

    private final Map<String, String> values;

    private Config(Map<String, String> values) {
        this.values = Map.copyOf(values);
    }

    public static Config defaults() {
        return new Config(DEFAULTS);
    }

    public static Config load(Path file, Map<String, String> env, String[] args) {
        Map<String, String> v = new LinkedHashMap<>(DEFAULTS);
        if (file != null && Files.exists(file)) {
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            } catch (IOException e) {
                throw new UncheckedIOException("cannot read " + file, e);
            }
            for (String k : p.stringPropertyNames()) v.put(k, p.getProperty(k).trim());
        }
        for (Map.Entry<String, String> e : env.entrySet()) {
            if (e.getKey().startsWith("TURNSTILE_")) {
                v.put(e.getKey().substring("TURNSTILE_".length()).toLowerCase().replace('_', '.'), e.getValue());
            }
        }
        for (String a : args) {
            if (!a.startsWith("--")) continue;
            int eq = a.indexOf('=');
            if (eq < 0) throw new IllegalArgumentException("expected --key=value, got " + a);
            v.put(a.substring(2, eq), a.substring(eq + 1));
        }
        Config c = new Config(v);
        c.validate();
        return c;
    }

    private void validate() {
        int port = integer("http.port");
        if (port < 0 || port > 65535) throw new IllegalArgumentException("http.port out of range: " + port);
        if (integer("hold.ttl.seconds") <= 0) throw new IllegalArgumentException("hold.ttl.seconds must be positive");
        string("data.dir");
    }

    public String string(String key) {
        String s = values.get(key);
        if (s == null || s.isBlank()) throw new IllegalArgumentException("missing setting: " + key);
        return s;
    }

    public int integer(String key) {
        String s = string(key);
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " is not a number: " + s);
        }
    }

    public int httpPort() {
        return integer("http.port");
    }

    public String httpHost() {
        return string("http.host");
    }

    public Path dataDir() {
        return Path.of(string("data.dir"));
    }

    public Duration holdTtl() {
        return Duration.ofSeconds(integer("hold.ttl.seconds"));
    }

    public String logLevel() {
        return string("log.level");
    }

    public Map<String, String> asMap() {
        return new TreeMap<>(values);
    }
}
