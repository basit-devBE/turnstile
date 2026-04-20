package turnstile.testkit;

import static turnstile.testkit.Assert.*;

public class AssertTest {
    @Test
    public void equalPassesOnEqualValues() {
        equal(3L, 3L);
        equal("a", "a");
    }

    @Test
    public void equalFailsWithBothValuesInTheMessage() {
        AssertionError e = throwsA(AssertionError.class, () -> equal(1L, 2L, "count"));
        contains(e.getMessage(), "count: expected <1> but was <2>");
    }

    @Test
    public void throwsAFailsWhenNothingIsThrown() {
        throwsA(AssertionError.class, () -> throwsA(IllegalStateException.class, () -> {}));
    }
}
