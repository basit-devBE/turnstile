package turnstile.money;

import static turnstile.testkit.Assert.*;

import turnstile.testkit.Test;

public class MoneyTest {
    @Test
    public void parsesWholeAndFractionalCedis() {
        equal(10000L, Money.parse("100"));
        equal(10050L, Money.parse("100.5"));
        equal(10050L, Money.parse("100.50"));
        equal(1L, Money.parse("0.01"));
        equal(0L, Money.parse("0"));
    }

    @Test
    public void rejectsAnythingThatIsNotAPlainAmount() {
        for (String bad : new String[] {"", "-1", "+1", "1e3", "1,000", "1.", ".5", "1.005", "abc", " 1", "1 "}) {
            throwsA(IllegalArgumentException.class, () -> Money.parse(bad));
        }
    }

    @Test
    public void rejectsAmountsAboveTheMaximum() {
        throwsA(IllegalArgumentException.class, () -> Money.parse("10000000000.01"));
        throwsA(IllegalArgumentException.class, () -> Money.parse("99999999999999999999"));
        equal(Money.MAX_PESEWAS, Money.parse("10000000000"));
    }

    @Test
    public void formatsWithTwoDecimals() {
        equal("100.00", Money.format(10000));
        equal("0.05", Money.format(5));
        equal("-10.50", Money.format(-1050));
        equal("0.00", Money.format(0));
    }

    @Test
    public void formatAndParseRoundTrip() {
        for (long p : new long[] {0, 1, 9, 10, 99, 100, 101, 123456789, Money.MAX_PESEWAS}) {
            equal(p, Money.parse(Money.format(p)));
        }
    }

    @Test
    public void requirePositiveRejectsZeroAndNegative() {
        throwsA(IllegalArgumentException.class, () -> Money.requirePositive(0));
        throwsA(IllegalArgumentException.class, () -> Money.requirePositive(-5));
        equal(5L, Money.requirePositive(5));
    }
}
