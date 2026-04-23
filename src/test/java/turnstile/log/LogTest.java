package turnstile.log;

import static turnstile.testkit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import turnstile.testkit.Test;

public class LogTest {
    private String capture(Runnable body) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Log.setOutput(new PrintStream(bytes, true, StandardCharsets.UTF_8),
                Clock.fixed(Instant.parse("2026-04-22T10:00:00Z"), ZoneOffset.UTC));
        try {
            body.run();
        } finally {
            Log.setOutput(System.err, Clock.systemUTC());
            Log.setLevel("info");
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }

    @Test
    public void writesKeyValueLines() {
        String line = capture(() -> Log.get(LogTest.class).info("hold created", "hold", "h-1", "qty", 2));
        equal("ts=2026-04-22T10:00:00Z level=info logger=LogTest msg=\"hold created\" hold=h-1 qty=2\n", line);
    }

    @Test
    public void dropsLinesBelowTheLevel() {
        String out = capture(() -> {
            Log.setLevel("warn");
            Log.get(LogTest.class).info("quiet");
            Log.get(LogTest.class).warn("loud");
        });
        isFalse(out.contains("quiet"));
        contains(out, "msg=loud");
    }

    @Test
    public void quotesValuesThatNeedIt() {
        equal("plain", Log.quote("plain"));
        equal("\"\"", Log.quote(""));
        equal("\"a=b\"", Log.quote("a=b"));
        equal("\"say \\\"hi\\\"\"", Log.quote("say \"hi\""));
        equal("\"two\\nlines\"", Log.quote("two\nlines"));
    }

    @Test
    public void oddKeyValueCountIsABug() {
        capture(() -> throwsA(IllegalArgumentException.class, () -> Log.get(LogTest.class).info("x", "lonely")));
    }
}
