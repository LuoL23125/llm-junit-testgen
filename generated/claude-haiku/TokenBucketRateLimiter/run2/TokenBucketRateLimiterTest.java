package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class TokenBucketRateLimiterTest {

    /** A controllable clock for tests. */
    private static final class FakeClock {
        private long now;

        FakeClock(long start) {
            this.now = start;
        }

        long get() {
            return now;
        }

        void advance(long nanos) {
            now += nanos;
        }

        void set(long nanos) {
            now = nanos;
        }
    }

    private FakeClock clock;

    @BeforeEach
    void setUp() {
        clock = new FakeClock(1_000L);
    }

    private TokenBucketRateLimiter limiter(long capacity, long refillTokens, long periodNanos) {
        return new TokenBucketRateLimiter(capacity, refillTokens, periodNanos, clock::get);
    }

    // ---------- Constructor validation ----------

    @Test
    @DisplayName("constructor rejects capacity < 1")
    void constructorRejectsZeroCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(0, 1, 100, clock::get));
    }

    @Test
    @DisplayName("constructor rejects negative capacity")
    void constructorRejectsNegativeCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(-5, 1, 100, clock::get));
    }

    @Test
    @DisplayName("constructor rejects refillTokens < 1")
    void constructorRejectsZeroRefillTokens() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(10, 0, 100, clock::get));
    }

    @Test
    @DisplayName("constructor rejects refillPeriodNanos < 1")
    void constructorRejectsZeroPeriod() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(10, 1, 0, clock::get));
    }

    @Test
    @DisplayName("constructor rejects null clock with NullPointerException")
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class,
                () -> new TokenBucketRateLimiter(10, 1, 100, null));
    }

    @Test
    @DisplayName("constructor accepts minimum valid values")
    void constructorAcceptsMinimums() {
        TokenBucketRateLimiter l = new TokenBucketRateLimiter(1, 1, 1, clock::get);
        assertEquals(1, l.capacity());
        assertEquals(1, l.availableTokens());
    }

    // ---------- Initial state ----------

    @Test
    @DisplayName("bucket starts full")
    void startsFull() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertEquals(5, l.availableTokens());
        assertEquals(5, l.capacity());
    }

    // ---------- tryAcquire basics ----------

    @Test
    @DisplayName("tryAcquire() takes one token")
    void tryAcquireNoArgTakesOne() {
        TokenBucketRateLimiter l = limiter(3, 1, 100);
        assertTrue(l.tryAcquire());
        assertEquals(2, l.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire(n) takes n tokens when available")
    void tryAcquireTakesN() {
        TokenBucketRateLimiter l = limiter(10, 1, 100);
        assertTrue(l.tryAcquire(4));
        assertEquals(6, l.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire(capacity) empties the bucket")
    void tryAcquireAllTokens() {
        TokenBucketRateLimiter l = limiter(7, 1, 100);
        assertTrue(l.tryAcquire(7));
        assertEquals(0, l.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire returns false when empty")
    void returnsFalseWhenEmpty() {
        TokenBucketRateLimiter l = limiter(1, 1, 100);
        assertTrue(l.tryAcquire());
        assertFalse(l.tryAcquire());
    }

    @Test
    @DisplayName("tryAcquire is all-or-nothing: failed request consumes nothing")
    void allOrNothing() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(3));
        assertFalse(l.tryAcquire(3));
        assertEquals(2, l.availableTokens());
        assertTrue(l.tryAcquire(2));
    }

    @Test
    @DisplayName("tryAcquire(permits) rejects permits greater than capacity")
    void rejectsPermitsAboveCapacity() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(6));
        assertEquals(5, l.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire(0) throws IllegalArgumentException")
    void rejectsZeroPermits() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(0));
    }

    @Test
    @DisplayName("tryAcquire(negative) throws IllegalArgumentException")
    void rejectsNegativePermits() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(-1));
    }

    // ---------- Refill behavior ----------

    @Test
    @DisplayName("no refill before a full period elapses")
    void noRefillBeforePeriod() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        clock.advance(99);
        assertEquals(0, l.availableTokens());
    }

    @Test
    @DisplayName("one period adds refillTokens")
    void oneRefillPeriod() {
        TokenBucketRateLimiter l = limiter(5, 2, 100);
        assertTrue(l.tryAcquire(5));
        clock.advance(100);
        assertEquals(2, l.availableTokens());
    }

    @Test
    @DisplayName("multiple periods add multiple batches")
    void multiplePeriods() {
        TokenBucketRateLimiter l = limiter(10, 1, 100);
        assertTrue(l.tryAcquire(10));
        clock.advance(350);
        assertEquals(3, l.availableTokens());
    }

    @Test
    @DisplayName("refill is capped at capacity")
    void refillCappedAtCapacity() {
        TokenBucketRateLimiter l = limiter(5, 3, 100);
        assertTrue(l.tryAcquire(1));
        clock.advance(10_000);
        assertEquals(5, l.availableTokens());
    }

    @Test
    @DisplayName("partial period remainder is carried over")
    void partialPeriodCarryOver() {
        TokenBucketRateLimiter l = limiter(10, 1, 100);
        assertTrue(l.tryAcquire(10));
        clock.advance(150);
        assertEquals(1, l.availableTokens());
        clock.advance(50);
        assertEquals(2, l.availableTokens());
    }

    @Test
    @DisplayName("tokens are refilled before tryAcquire decides")
    void refillBeforeAcquire() {
        TokenBucketRateLimiter l = limiter(2, 1, 100);
        assertTrue(l.tryAcquire(2));
        assertFalse(l.tryAcquire());
        clock.advance(100);
        assertTrue(l.tryAcquire());
    }

    @Test
    @DisplayName("refill does not overflow after a very long idle time")
    void noOverflowAfterHugeGap() {
        TokenBucketRateLimiter l = limiter(5, Long.MAX_VALUE / 2, 1);
        assertTrue(l.tryAcquire(5));
        clock.advance(Long.MAX_VALUE / 4);
        assertEquals(5, l.availableTokens());
    }

    @Test
    @DisplayName("clock moving backwards adds no tokens")
    void clockGoingBackwards() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        clock.advance(-500);
        assertEquals(0, l.availableTokens());
    }

    @Test
    @DisplayName("refill resumes after clock passes reference time again")
    void refillResumesAfterBackwardsClock() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        clock.set(1_000L + 1_000L);
        assertEquals(5, l.availableTokens());
        assertTrue(l.tryAcquire(5));
        clock.set(1_000L + 500L);
        assertEquals(0, l.availableTokens());
        clock.set(1_000L + 1_000L + 100L);
        assertEquals(1, l.availableTokens());
    }

    // ---------- nanosUntilAvailable ----------

    @Test
    @DisplayName("nanosUntilAvailable is 0 when tokens are available")
    void nanosUntilZeroWhenAvailable() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertEquals(0, l.nanosUntilAvailable(5));
    }

    @Test
    @DisplayName("nanosUntilAvailable for one missing token at period start")
    void nanosUntilOneMissingFreshPeriod() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        assertEquals(100, l.nanosUntilAvailable(1));
    }

    @Test
    @DisplayName("nanosUntilAvailable accounts for elapsed time in current period")
    void nanosUntilAccountsForElapsed() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        clock.advance(30);
        assertEquals(70, l.nanosUntilAvailable(1));
    }

    @Test
    @DisplayName("nanosUntilAvailable uses ceiling division of periods")
    void nanosUntilCeilingPeriods() {
        TokenBucketRateLimiter l = limiter(10, 3, 100);
        assertTrue(l.tryAcquire(10));
        // need 4 tokens -> ceil(4/3) = 2 periods
        assertEquals(200, l.nanosUntilAvailable(4));
    }

    @Test
    @DisplayName("nanosUntilAvailable rejects invalid permits")
    void nanosUntilRejectsInvalidPermits() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> l.nanosUntilAvailable(0));
        assertThrows(IllegalArgumentException.class, () -> l.nanosUntilAvailable(6));
    }

    @Test
    @DisplayName("waiting the reported nanos makes the permits available")
    void nanosUntilIsAccurate() {
        TokenBucketRateLimiter l = limiter(4, 2, 100);
        assertTrue(l.tryAcquire(4));
        long wait = l.nanosUntilAvailable(3);
        clock.advance(wait);
        assertTrue(l.tryAcquire(3));
    }

    // ---------- Parameterized ----------

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 5, 10})
    @DisplayName("can drain exactly capacity tokens in one call for various capacities")
    void drainCapacityParameterized(long capacity) {
        TokenBucketRateLimiter l = limiter(capacity, 1, 100);
        assertTrue(l.tryAcquire(capacity));
        assertEquals(0, l.availableTokens());
        assertFalse(l.tryAcquire());
    }
}
