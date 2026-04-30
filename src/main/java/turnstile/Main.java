package turnstile;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import turnstile.config.Config;
import turnstile.http.HttpApi;
import turnstile.http.Response;
import turnstile.http.Router;
import turnstile.log.Log;

public final class Main {
    public static final String VERSION = "0.1.0";

    private Main() {}

    public static void main(String[] args) {
        System.exit(run(args, System.getenv(), System.out, System.err));
    }

    static int run(String[] args, Map<String, String> env, PrintStream out, PrintStream err) {
        if (args.length == 0) {
            usage(err);
            return 2;
        }
        String command = args[0];
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        try {
            return switch (command) {
                case "serve" -> serve(load(rest, env));
                case "config" -> {
                    load(rest, env).asMap().forEach((k, v) -> out.println(k + "=" + v));
                    yield 0;
                }
                case "version" -> {
                    out.println("turnstile " + VERSION);
                    yield 0;
                }
                case "help", "-h", "--help" -> {
                    usage(out);
                    yield 0;
                }
                default -> {
                    err.println("unknown command: " + command);
                    usage(err);
                    yield 2;
                }
            };
        } catch (IllegalArgumentException e) {
            err.println("error: " + e.getMessage());
            return 2;
        }
    }

    private static Config load(String[] args, Map<String, String> env) {
        String file = env.getOrDefault("TURNSTILE_CONFIG", "turnstile.properties");
        Config config = Config.load(Path.of(file), env, args);
        Log.setLevel(config.logLevel());
        return config;
    }

    static Router routes() {
        return new Router().get("/health", r -> Response.ok(Map.of("status", "ok", "version", VERSION)));
    }

    private static int serve(Config config) {
        HttpApi api;
        try {
            api = HttpApi.start(config.httpHost(), config.httpPort(), routes());
        } catch (IOException e) {
            System.err.println("error: cannot listen on " + config.httpHost() + ":" + config.httpPort() + ": " + e.getMessage());
            return 1;
        }
        CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            api.close();
            stopped.countDown();
        }));
        try {
            stopped.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return 0;
    }

    private static void usage(PrintStream s) {
        s.println("usage: turnstile <command> [--key=value ...]");
        s.println();
        s.println("commands:");
        s.println("  serve     start the HTTP API");
        s.println("  config    print the settings in effect");
        s.println("  version   print the version");
    }
}
