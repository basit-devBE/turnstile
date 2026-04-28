package turnstile.time;

import static turnstile.testkit.Assert.*;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import turnstile.testkit.Test;

public class TimeTest {
    @Test
    public void manualClockOnlyMovesWhenTold() {
        ManualClock c = new ManualClock(Instant.parse("2026-04-28T12:00:00Z"));
        equal(Instant.parse("2026-04-28T12:00:00Z"), c.instant());
        c.advance(Duration.ofMinutes(10));
        equal(Instant.parse("2026-04-28T12:10:00Z"), c.instant());
        throwsA(IllegalArgumentException.class, () -> c.advance(Duration.ofSeconds(-1)));
        throwsA(IllegalArgumentException.class, () -> c.set(Instant.parse("2026-04-28T11:00:00Z")));
    }

    @Test
    public void idsArePrefixedAndDistinct() {
        Ids ids = new Ids(new Random(1));
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            String id = ids.next("hold");
            check(id.matches("hold_[0-9a-z]{16}"), id);
            isTrue(seen.add(id));
        }
    }

    @Test
    public void sameSeedGivesSameIds() {
        equal(new Ids(new Random(9)).next("tkt"), new Ids(new Random(9)).next("tkt"));
    }

    @Test
    public void codesAreUpperCaseAndReadable() {
        String code = new Ids(new Random(3)).code(8);
        check(code.matches("[0-9A-Z]{8}") && !code.matches(".*[ILOU].*"), code);
    }
}
