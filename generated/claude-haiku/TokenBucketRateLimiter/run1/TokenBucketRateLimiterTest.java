package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class TokenBucketRateLimiterTest {

    /** A controllable clock for deterministic tests. */
    private static final class FakeClock implements java.util.function.LongSupplier {
        private long nanos;

        FakeClock(long start) {
            this.nanos = start;
        }

        void advance(long delta) {
            nanos += delta;
        }

        void set(long value) {
            nanos = value;
        }

        @Override
        public long getAsLong() {
            return nanos;
        }
    }

    private FakeClock clock;

    @BeforeEach
    void setUp() {
        clock = new FakeClock(1_000L);
    }

    private TokenBucketRateLimiter limiter(long capacity, long refillTokens, long periodNanos) {
        return new TokenBucketRateLimiter(capacity, refillTokens, periodNanos, clock);
    }

    // ---------- Construction ----------

    @Test
    @DisplayName("bucket starts full")
    void startsFull() {
        TokenBucketRateLimiter rl = limiter(5, 1, 100);
        assertEquals(5, rl.availableTokens());
        assertEquals(5, rl.capacity());
    }

    @Test
    @DisplayName("constructor rejects capacity < 1")
    void rejectsZeroCapacity() {
        assertThrows(IllegalArgumentException.class, () -> limiter(0, 1, 100));
    }

    @Test
    @DisplayName("constructor rejects negative capacity")
    void rejectsNegativeCapacity() {
        assertThrows(IllegalArgumentException.class, () -> limiter(-1, 1, 100));
    }

    @Test
    @DisplayName("constructor rejects refillTokens < 1")
    void rejectsZeroRefillTokens() {
        assertThrows(IllegalArgumentException.class, () -> limiter(5, 0, 100));
    }

    @Test
    @DisplayName("constructor rejects refillPeriodNanos < 1")
    void rejectsZeroPeriod() {
        assertThrows(IllegalArgumentException.class, () -> limiter(5, 1, 0));
    }

    @Test
    @DisplayName("constructor rejects null clock")
    void rejectsNullClock() {
        assertThrows(NullPointerException.class,
                () -> new TokenBucketRateLimiter(5, 1, 100, null));
    }

    // ---------- tryAcquire basics ----------

    @Test
    @DisplayName("tryAcquire() consumes one token")
    void singleAcquireConsumesOne() {
        TokenBucketRateLimiter rl = limiter(3, 1, 100);
        assertTrue(rl.tryAcquire());
        assertEquals(2, rl.availableTokens());
    }

    @Test
    @DisplayName("exhausting the bucket returns false")
    void exhaustionReturnsFalse() {
        TokenBucketRateLimiter rl = limiter(3, 1, 100);
        assertTrue(rl.tryAcquire());
        assertTrue(rl.tryAcquire());
        assertTrue(rl.tryAcquire());
        assertFalse(rl.tryAcquire());
        assertEquals(0, rl.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire(n) takes n tokens when available")
    void multiPermitAcquire() {
        TokenBucketRateLimiter rl = limiter(10, 1, 100);
        assertTrue(rl.tryAcquire(4));
        assertEquals(6, rl.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire(n) is all-or-nothing: failure consumes nothing")
    void allOrNothing() {
        TokenBucketRateLimiter rl = limiter(5, 1, 100);
        assertTrue(rl.tryAcquire(3));
        assertFalse(rl.tryAcquire(3));
        assertEquals(2, rl.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire(capacity) succeeds on a full bucket")
    void acquireWholeCapacity() {
        TokenBucketRateLimiter rl = limiter(4, 1, 100);
        assertTrue(rl.tryAcquire(4));
        assertEquals(0, rl.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire(permits) rejects permits < 1")
    void acquireRejectsZero() {
        TokenBucketRateLimiter rl = limiter(4, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> rl.tryAcquire(0));
    }

    @Test
    @DisplayName("tryAcquire(permits) rejects negative permits")
    void acquireRejectsNegative() {
        TokenBucketRateLimiter rl = limiter(4, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> rl.tryAcquire(-3));
    }

    @Test
    @DisplayName("tryAcquire(permits) rejects permits > capacity")
    void acquireRejectsOverCapacity() {
        TokenBucketRateLimiter rl = limiter(4, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> rl.tryAcquire(5));
    }

    @Test
    @DisplayName("invalid acquire does not consume tokens")
    void invalidAcquireLeavesTokens() {
        TokenBucketRateLimiter rl = limiter(4, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> rl.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> rl.tryAcquire(99));
        assertEquals(4, rl.availableTokens());
    }

    // ---------- Refill behavior ----------

    @Test
    @DisplayName("no refill before a full period elapses")
    void noRefillBeforePeriod() {
        TokenBucketRateLimiter rl = limiter(3, 1, 100);
        rl.tryAcquire(3);
        clock.advance(99);
        assertEquals(0, rl.availableTokens());
    }

    @Test
    @DisplayName("one token refilled after exactly one period")
    void refillAfterOnePeriod() {
        TokenBucketRateLimiter rl = limiter(3, 1, 100);
        rl.tryAcquire(3);
        clock.advance(100);
        assertEquals(1, rl.availableTokens());
    }

    @Test
    @DisplayName("refill adds refillTokens per period")
    void refillAddsBatch() {
        TokenBucketRateLimiter rl = limiter(10, 3, 100);
        rl.tryAcquire(10);
        clock.advance(100);
        assertEquals(3, rl.availableTokens());
    }

    @Test
    @DisplayName("refill is discrete: multiple elapsed periods add multiple batches")
    void multiplePeriodsAccumulate() {
        TokenBucketRateLimiter rl = limiter(10, 2, 100);
        rl.tryAcquire(10);
        clock.advance(350); // 3 full periods
        assertEquals(6, rl.availableTokens());
    }

    @Test
    @DisplayName("partial period leftover is carried forward")
    void leftoverCarriedForward() {
        TokenBucketRateLimiter rl = limiter(10, 1, 100);
        rl.tryAcquire(10);
        clock.advance(150);
        assertEquals(1, rl.availableTokens());
        clock.advance(50);
        assertEquals(2, rl.availableTokens());
    }

    @Test
    @DisplayName("refill never exceeds capacity")
    void refillCapped() {
        TokenBucketRateLimiter rl = limiter(5, 2, 100);
        rl.tryAcquire(1);
        clock.advance(10_000);
        assertEquals(5, rl.availableTokens());
    }

    @Test
    @DisplayName("refill capped at capacity even when batch would overshoot")
    void refillCappedPartialBatch() {
        TokenBucketRateLimiter rl = limiter(5, 3, 100);
        rl.tryAcquire(1); // 4 tokens
        clock.advance(100);
        assertEquals(5, rl.availableTokens());
    }

    @Test
    @DisplayName("refill is lazy: tokens appear on next call that reads state")
    void lazyRefillViaTryAcquire() {
        TokenBucketRateLimiter rl = limiter(1, 1, 100);
        assertTrue(rl.tryAcquire());
        assertFalse(rl.tryAcquire());
        clock.advance(100);
        assertTrue(rl.tryAcquire());
    }

    @Test
    @DisplayName("long idle time does not overflow and yields full bucket")
    void veryLongIdleSaturates() {
        TokenBucketRateLimiter rl = limiter(5, 1, 1);
        rl.tryAcquire(5);
        clock.advance(Long.MAX_VALUE / 2);
        assertEquals(5, rl.availableTokens());
    }

    // ---------- Clock moving backwards ----------

    @Test
    @DisplayName("clock moving backwards adds no tokens")
    void clockBackwardsNoRefill() {
        TokenBucketRateLimiter rl = limiter(3, 1, 100);
        rl.tryAcquire(3);
        clock.advance(-500);
        assertEquals(0, rl.availableTokens());
    }

    @Test
    @DisplayName("refill resumes once clock passes the reference time again")
    void clockBackwardsThenRecovers() {
        TokenBucketRateLimiter rl = limiter(3, 1, 100);
        rl.tryAcquire(3);
        clock.advance(-500);
        assertEquals(0, rl.availableTokens());
        // reference time is unchanged, so 100 ns after it is the first refill point
        clock.advance(600); // now 100 ns past original reference
        assertEquals(1, rl.availableTokens());
    }

    // ---------- nanosUntilAvailable ----------

    @Test
    @DisplayName("nanosUntilAvailable is 0 when tokens are available")
    void nanosZeroWhenAvailable() {
        TokenBucketRateLimiter rl = limiter(3, 1, 100);
        assertEquals(0, rl.nanosUntilAvailable(3));
    }

    @Test
    @DisplayName("nanosUntilAvailable for empty bucket with fresh period")
    void nanosFullPeriodWhenEmpty() {
        TokenBucketRateLimiter rl = limiter(3, 1, 100);
        rl.tryAcquire(3);
        assertEquals(100, rl.nanosUntilAvailable(1));
    }

    @Test
    @DisplayName("nanosUntilAvailable accounts for elapsed time in current period")
    void nanosAccountsForElapsed() {
        TokenBucketRateLimiter rl = limiter(3, 1, 100);
        rl.tryAcquire(3);
        clock.advance(40);
        assertEquals(60, rl.nanosUntilAvailable(1));
    }

    @Test
    @DisplayName("nanosUntilAvailable scales with periods needed")
    void nanosMultiplePeriods() {
        TokenBucketRateLimiter rl = limiter(10, 2, 100);
        rl.tryAcquire(10);
        // need 6 tokens -> 3 periods at 2 tokens each
        assertEquals(300, rl.nanosUntilAvailable(6));
    }

    @Test
    @DisplayName("nanosUntilAvailable uses ceiling division for partial batches")
    void nanosCeilingDivision() {
        TokenBucketRateLimiter rl = limiter(10, 3, 100);
        rl.tryAcquire(10);
        // need 4 tokens -> ceil(4/3)=2 periods
        assertEquals(200, rl.nanosUntilAvailable(4));
    }

    @Test
    @DisplayName("nanosUntilAvailable is consistent with actual availability")
    void nanosMatchesAvailability() {
        TokenBucketRateLimiter rl = limiter(4, 1, 100);
        rl.tryAcquire(4);
        long wait = rl.nanosUntilAvailable(2);
        clock.advance(wait - 1);
        assertFalse(rl.tryAcquire(2));
        clock.advance(1);
        assertTrue(rl.tryAcquire(2));
    }

    @Test
    @DisplayName("nanosUntilAvailable rejects invalid permits")
    void nanosRejectsInvalid() {
        TokenBucketRateLimiter rl = limiter(4, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> rl.nanosUntilAvailable(0));
        assertThrows(IllegalArgumentException.class, () -> rl.nanosUntilAvailable(5));
    }

    // ---------- Parameterized ----------

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 5, 10})
    @DisplayName("full bucket can be drained one token at a time")
    void drainOneAtATime(long capacity) {
        TokenBucketRateLimiter rl = limiter(capacity, 1, 100);
        for (long i = 0; i < capacity; i++) {
            assertTrue(rl.tryAcquire());
        }
        assertFalse(rl.tryAcquire());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    @DisplayName("non-positive capacity is rejected")
    void nonPositiveCapacityRejected(long capacity) {
        assertThrows(IllegalArgumentException.class, () -> limiter(capacity, 1, 100));
    }
}
