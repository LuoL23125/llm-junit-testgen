package edu.neu.testgen;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenBucketRateLimiterTest {

    private static final class SettableClock implements LongSupplier {
        private long time;

        SettableClock(long initialTime) {
            this.time = initialTime;
        }

        void advance(long deltaNanos) {
            this.time += deltaNanos;
        }

        void set(long newTime) {
            this.time = newTime;
        }

        @Override
        public long getAsLong() {
            return time;
        }
    }

    // -------------------------------------------------------------------------
    // Constructor validations
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Constructor throws NullPointerException when clock is null")
    void constructorNullClockThrowsNpe() {
        assertThrows(NullPointerException.class, () ->
                new TokenBucketRateLimiter(10, 1, 100, null)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    @DisplayName("Constructor throws IllegalArgumentException for non-positive capacity")
    void constructorInvalidCapacityThrows(long capacity) {
        assertThrows(IllegalArgumentException.class, () ->
                new TokenBucketRateLimiter(capacity, 1, 100, () -> 0L)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    @DisplayName("Constructor throws IllegalArgumentException for non-positive refillTokens")
    void constructorInvalidRefillTokensThrows(long refillTokens) {
        assertThrows(IllegalArgumentException.class, () ->
                new TokenBucketRateLimiter(10, refillTokens, 100, () -> 0L)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    @DisplayName("Constructor throws IllegalArgumentException for non-positive refillPeriodNanos")
    void constructorInvalidRefillPeriodNanosThrows(long refillPeriodNanos) {
        assertThrows(IllegalArgumentException.class, () ->
                new TokenBucketRateLimiter(10, 1, refillPeriodNanos, () -> 0L)
        );
    }

    @Test
    @DisplayName("Bucket starts completely full with matching capacity")
    void bucketStartsFull() {
        SettableClock clock = new SettableClock(1_000L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);

        assertEquals(5, limiter.capacity());
        assertEquals(5, limiter.availableTokens());
    }

    // -------------------------------------------------------------------------
    // Acquisition logic
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("tryAcquire() defaults to consuming 1 permit successfully")
    void tryAcquireSinglePermitSuccess() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);

        assertTrue(limiter.tryAcquire());
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire(permits) consumes exact requested permits")
    void tryAcquireMultiPermitsSuccess() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);

        assertTrue(limiter.tryAcquire(4));
        assertEquals(6, limiter.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire is all-or-nothing: fails and consumes 0 if not enough permits")
    void tryAcquireInsufficientPermitsAllOrNothing() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);

        assertTrue(limiter.tryAcquire(4));
        assertEquals(1, limiter.availableTokens());

        assertFalse(limiter.tryAcquire(2));
        assertEquals(1, limiter.availableTokens());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    @DisplayName("tryAcquire throws IllegalArgumentException for permits < 1")
    void tryAcquirePermitsLessThanOneThrows(long permits) {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);

        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(permits));
    }

    @Test
    @DisplayName("tryAcquire throws IllegalArgumentException for permits > capacity")
    void tryAcquirePermitsGreaterThanCapacityThrows() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);

        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(6));
    }

    // -------------------------------------------------------------------------
    // Refill logic and discrete time tracking
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("No tokens added before a full period elapses")
    void noRefillBeforeFullPeriod() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);

        assertTrue(limiter.tryAcquire(5));
        assertEquals(0, limiter.availableTokens());

        clock.advance(99);
        assertEquals(0, limiter.availableTokens());
    }

    @Test
    @DisplayName("Partial periods accumulate across multiple calls")
    void partialPeriodPreservedAcrossCalls() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);

        assertTrue(limiter.tryAcquire(5));

        // Advance 150 ns: 1 full period (100 ns) elapsed, 50 ns left over
        clock.advance(150);
        assertEquals(2, limiter.availableTokens());

        // Advance another 50 ns: total elapsed from last refill is 100 ns -> 2nd refill triggers
        clock.advance(50);
        assertEquals(4, limiter.availableTokens());
    }

    @Test
    @DisplayName("Refill never exceeds capacity (capped at max)")
    void refillNeverExceedsCapacity() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 3, 100, clock);

        assertTrue(limiter.tryAcquire(1)); // 4 remaining
        clock.advance(200);                // 2 periods * 3 tokens = 6 added -> capped at 5

        assertEquals(5, limiter.availableTokens());
    }

    @Test
    @DisplayName("Large elapsed time handles multiplication overflow gracefully")
    void refillHandlesPotentialOverflowWithLongElapsedTime() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 5, 100, clock);

        assertTrue(limiter.tryAcquire(10));
        assertEquals(0, limiter.availableTokens());

        // Very large jump in time
        clock.set(Long.MAX_VALUE / 2);
        assertEquals(10, limiter.availableTokens());
    }

    @Test
    @DisplayName("Refills happen lazily before tryAcquire evaluates permit availability")
    void lazyRefillOccursBeforeTryAcquire() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);

        assertTrue(limiter.tryAcquire(5));
        assertEquals(0, limiter.availableTokens());

        clock.advance(100); // 2 tokens refilled lazily on tryAcquire call
        assertTrue(limiter.tryAcquire(2));
        assertEquals(0, limiter.availableTokens());
    }

    // -------------------------------------------------------------------------
    // Backward clock handling
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Clock moving backwards adds no tokens and preserves reference time")
    void clockMovingBackwardsDoesNotRefillOrCorruptReferenceTime() {
        SettableClock clock = new SettableClock(1_000L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);

        assertTrue(limiter.tryAcquire(5));
        assertEquals(0, limiter.availableTokens());

        // Clock goes backwards
        clock.set(500L);
        assertEquals(0, limiter.availableTokens());

        // Returns to initial point: still 0 elapsed, no refill
        clock.set(1_000L);
        assertEquals(0, limiter.availableTokens());

        // Moves 100 ns past initial point: exactly 1 period elapsed
        clock.set(1_100L);
        assertEquals(2, limiter.availableTokens());
    }

    // -------------------------------------------------------------------------
    // nanosUntilAvailable calculations and edge cases
    // -------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    @DisplayName("nanosUntilAvailable throws IllegalArgumentException for permits < 1")
    void nanosUntilAvailableInvalidLowPermitsThrows(long permits) {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);

        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(permits));
    }

    @Test
    @DisplayName("nanosUntilAvailable throws IllegalArgumentException for permits > capacity")
    void nanosUntilAvailablePermitsExceedingCapacityThrows() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);

        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(6));
    }

    @Test
    @DisplayName("nanosUntilAvailable returns 0 when enough tokens are already available")
    void nanosUntilAvailableReturnsZeroWhenTokensAvailable() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);

        assertEquals(0, limiter.nanosUntilAvailable(3));
        assertEquals(0, limiter.nanosUntilAvailable(5));
    }

    @Test
    @DisplayName("nanosUntilAvailable calculates wait time accounting for partial periods elapsed")
    void nanosUntilAvailableCalculatesCorrectWaitTime() {
        SettableClock clock = new SettableClock(0L);
        // capacity=10, refillTokens=3 per 100ns
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);

        assertTrue(limiter.tryAcquire(10)); // 0 tokens left

        // Need 5 tokens. Missing = 5.
        // periodsNeeded = ceil(5 / 3) = 2 periods (200 ns).
        // clock at 0 -> 200 ns wait.
        assertEquals(200, limiter.nanosUntilAvailable(5));

        // Advance 40 ns into the period. Still 0 tokens, but 40 ns already elapsed in current period.
        // Wait should be 200 - 40 = 160 ns.
        clock.advance(40);
        assertEquals(160, limiter.nanosUntilAvailable(5));
    }

    @Test
    @DisplayName("nanosUntilAvailable handles clock moving backwards without negative elapsed time")
    void nanosUntilAvailableWithClockMovingBackwards() {
        SettableClock clock = new SettableClock(1_000L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);

        assertTrue(limiter.tryAcquire(5)); // 0 tokens left

        // Clock moves backwards: elapsedInCurrentPeriod clamped to 0 via Math.max(0, ...)
        clock.set(800L);
        // Missing = 2 -> 1 periodNeeded * 100ns = 100ns
        assertEquals(100, limiter.nanosUntilAvailable(2));
    }

    @Test
    @DisplayName("nanosUntilAvailable triggers refill before computing requirement")
    void nanosUntilAvailablePerformsLazyRefillFirst() {
        SettableClock clock = new SettableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);

        assertTrue(limiter.tryAcquire(5));

        // Advance clock by 1 full period (100 ns)
        clock.advance(100);

        // Before checking, 2 tokens will be added lazily.
        // Requesting 2 tokens should report 0 ns wait.
        assertEquals(0, limiter.nanosUntilAvailable(2));
        // Tokens were not consumed, only checked
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    @DisplayName("Constructor samples clock at creation time")
    void constructorSamplesClockImmediately() {
        AtomicLong timeSource = new AtomicLong(500L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, timeSource::get);

        // Advance clock by 100ns relative to constructor time
        timeSource.set(600L);
        // Drain initial bucket
        assertTrue(limiter.tryAcquire(5));

        // Another 100ns
        timeSource.set(700L);
        assertEquals(2, limiter.availableTokens());
    }
}
