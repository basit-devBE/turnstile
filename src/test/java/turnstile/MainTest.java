package turnstile;

import static turnstile.testkit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.Random;
import turnstile.config.Config;
import turnstile.http.Response;
import turnstile.http.Router;
import turnstile.testkit.Test;
import turnstile.time.Ids;

public class MainTest {
    private record Run(int code, String out, String err) {}

    private static Run run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = Main.run(args, Map.of("TURNSTILE_CONFIG", "none.properties"),
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    @Test
    public void versionAndHelp() {
        Run v = run("version");
        equal(0, v.code());
        equal("turnstile " + Main.VERSION + "\n", v.out());
        Run h = run("help");
        equal(0, h.code());
        contains(h.out(), "serve");
    }

    @Test
    public void configShowsOverrides() {
        Run r = run("config", "--http.port=9999");
        equal(0, r.code());
        contains(r.out(), "http.port=9999\n");
        contains(r.out(), "hold.ttl.seconds=600\n");
    }

    @Test
    public void badUsageExitsWithTwo() {
        equal(2, run().code());
        Run unknown = run("dance");
        equal(2, unknown.code());
        contains(unknown.err(), "unknown command: dance");
        Run bad = run("config", "--http.port=x");
        equal(2, bad.code());
        contains(bad.err(), "http.port is not a number");
    }

    @Test
    public void healthRouteIsRegistered() {
        App app = App.create(Config.load(null, Map.of(), new String[] {"--auth.secret=" + "s".repeat(32)}),
                Clock.systemUTC(), new Ids(new Random(1)));
        Router.Match m = app.router().match("GET", "/health");
        Response r = ((Router.Match.Found) m).handler().handle(null);
        equal(200, r.status());
        contains(r.body(), "\"status\":\"ok\"");
    }
}
