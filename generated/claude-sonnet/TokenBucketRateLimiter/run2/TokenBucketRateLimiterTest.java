package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.LongSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TokenBucketRateLimiterTest {

    /** Manually controlled clock. */
    private static final class ManualClock implements LongSupplier {
        private long now;

        ManualClock(long start) {
            this.now = start;
        }

        void advance(long nanos) {
            now += nanos;
        }

        void set(long value) {
            now = value;
        }

        @Override
        public long getAsLong() {
            return now;
        }
    }

    // ---------------------------------------------------------------- constructor

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void constructorRejectsInvalidCapacity(long capacity) {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(capacity, 1, 100, new ManualClock(0)));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void constructorRejectsInvalidRefillTokens(long refillTokens) {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(5, refillTokens, 100, new ManualClock(0)));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void constructorRejectsInvalidRefillPeriod(long period) {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(5, 1, period, new ManualClock(0)));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class,
                () -> new TokenBucketRateLimiter(5, 1, 100, null));
    }

    @Test
    void capacityGetterReturnsConfiguredCapacity() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(7, 1, 100, new ManualClock(0));
        assertEquals(7, limiter.capacity());
    }

    // ---------------------------------------------------------------- basic acquire

    @Test
    void bucketStartsFull() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, new ManualClock(0));
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void tryAcquireConsumesOneToken() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, new ManualClock(0));
        assertTrue(limiter.tryAcquire());
        assertEquals(4, limiter.availableTokens());
    }

    @Test
    void tryAcquireFailsWhenExhausted() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, new ManualClock(0));
        assertTrue(limiter.tryAcquire());
        assertTrue(limiter.tryAcquire());
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire());
        assertEquals(0, limiter.availableTokens());
    }

    @Test
    void tryAcquireMultiplePermits() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, new ManualClock(0));
        assertTrue(limiter.tryAcquire(3));
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void tryAcquireAllCapacityAtOnce() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, new ManualClock(0));
        assertTrue(limiter.tryAcquire(5));
        assertEquals(0, limiter.availableTokens());
    }

    @Test
    void tryAcquireIsAllOrNothing() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, new ManualClock(0));
        assertTrue(limiter.tryAcquire(3));
        assertFalse(limiter.tryAcquire(3));
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void capacityOfOneWorks() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1, 100, new ManualClock(0));
        assertTrue(limiter.tryAcquire(1));
        assertFalse(limiter.tryAcquire());
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(2));
    }

    @Test
    void tryAcquireRejectsInvalidPermits() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, new ManualClock(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(-1));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(6));
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void nanosUntilAvailableRejectsInvalidPermits() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, new ManualClock(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(-3));
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(6));
    }

    // ---------------------------------------------------------------- refill

    @Test
    void noRefillBeforeFullPeriodElapses() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.advance(99);
        assertEquals(0, limiter.availableTokens());
        assertFalse(limiter.tryAcquire());
    }

    @Test
    void refillAddsBatchAtExactPeriodBoundary() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.advance(100);
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void refillIsDiscreteAndKeepsPartialPeriod() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.advance(150);
        assertEquals(1, limiter.availableTokens());
        clock.advance(50);
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void multiplePeriodsAddMultipleBatches() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.advance(100);
        assertEquals(2, limiter.availableTokens());
        clock.advance(250); // now 350: two more batches, 50 ns leftover
        assertEquals(6, limiter.availableTokens());
        clock.advance(50); // now 400: leftover completes another batch
        assertEquals(8, limiter.availableTokens());
    }

    @Test
    void refillNeverExceedsCapacity() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);
        assertTrue(limiter.tryAcquire(3));
        clock.advance(10_000);
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void refillCapsWhenPartialBatchWouldOverflow() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(3)); // 7 left
        clock.advance(100);
        assertEquals(9, limiter.availableTokens());
        clock.advance(100);
        assertEquals(10, limiter.availableTokens());
    }

    @Test
    void refillTokensLargerThanCapacityIsCapped() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 100, 10, clock);
        assertTrue(limiter.tryAcquire(5));
        clock.advance(10);
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void refillHappensLazilyOnTryAcquire() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);
        assertTrue(limiter.tryAcquire(2));
        assertFalse(limiter.tryAcquire());
        clock.advance(100);
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire());
    }

    @Test
    void timeSpentFullIsNotBanked() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        clock.advance(1000);
        assertTrue(limiter.tryAcquire(5));
        clock.advance(99);
        assertEquals(0, limiter.availableTokens());
        clock.advance(1);
        assertEquals(1, limiter.availableTokens());
    }

    @Test
    void veryLongElapsedTimeSaturatesWithoutOverflow() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1_000_000_000_000L, 1, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.set(Long.MAX_VALUE);
        assertEquals(10, limiter.availableTokens());
    }

    @Test
    void veryLongElapsedTimeWithSmallRefillFillsBucket() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1, 1, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.set(Long.MAX_VALUE);
        assertEquals(10, limiter.availableTokens());
    }

    @Test
    void worksWithNegativeClockValues() {
        ManualClock clock = new ManualClock(-1000);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertTrue(limiter.tryAcquire(5));
        clock.advance(200);
        assertEquals(2, limiter.availableTokens());
    }

    // ---------------------------------------------------------------- clock going backwards

    @Test
    void clockMovingBackwardsAddsNoTokens() {
        ManualClock clock = new ManualClock(1000);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertTrue(limiter.tryAcquire(5));
        clock.set(900);
        assertEquals(0, limiter.availableTokens());
        assertFalse(limiter.tryAcquire());
    }

    @Test
    void referenceTimeIsUnchangedWhenClockGoesBackwards() {
        ManualClock clock = new ManualClock(1000);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertTrue(limiter.tryAcquire(5));
        clock.set(500);
        assertEquals(0, limiter.availableTokens());
        clock.set(1050);
        assertEquals(0, limiter.availableTokens());
        clock.set(1100);
        assertEquals(1, limiter.availableTokens());
    }

    // ---------------------------------------------------------------- nanosUntilAvailable

    @Test
    void nanosUntilAvailableIsZeroWhenTokensAvailable() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, new ManualClock(0));
        assertEquals(0, limiter.nanosUntilAvailable(1));
        assertEquals(0, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableIsZeroWhenPartiallyDrainedButEnough() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1, 100, new ManualClock(0));
        assertTrue(limiter.tryAcquire(5));
        assertEquals(0, limiter.nanosUntilAvailable(5));
        assertEquals(100, limiter.nanosUntilAvailable(6));
    }

    @Test
    void nanosUntilAvailableUsesCeilingDivisionOfPeriods() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        assertEquals(100, limiter.nanosUntilAvailable(1));
        assertEquals(100, limiter.nanosUntilAvailable(2));
        assertEquals(200, limiter.nanosUntilAvailable(3));
        assertEquals(500, limiter.nanosUntilAvailable(10));
    }

    @Test
    void nanosUntilAvailableAccountsForElapsedTimeInCurrentPeriod() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.advance(30);
        assertEquals(70, limiter.nanosUntilAvailable(1));
        assertEquals(170, limiter.nanosUntilAvailable(3));
    }

    @Test
    void nanosUntilAvailableAfterPartialRefill() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.advance(130); // 2 tokens, 30 ns into the next period
        assertEquals(70, limiter.nanosUntilAvailable(3));
        assertEquals(0, limiter.nanosUntilAvailable(2));
    }

    @Test
    void nanosUntilAvailableDoesNotConsumeTokens() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(4));
        limiter.nanosUntilAvailable(10);
        assertEquals(6, limiter.availableTokens());
    }

    @Test
    void nanosUntilAvailableMatchesActualAvailability() {
        ManualClock clock = new ManualClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        long wait = limiter.nanosUntilAvailable(7);
        assertEquals(400, wait);
        clock.advance(wait - 1);
        assertFalse(limiter.tryAcquire(7));
        clock.advance(1);
        assertTrue(limiter.tryAcquire(7));
    }

    @Test
    void nanosUntilAvailableWhenClockMovedBackwards() {
        ManualClock clock = new ManualClock(1000);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertTrue(limiter.tryAcquire(5));
        clock.set(900);
        assertEquals(100, limiter.nanosUntilAvailable(1));
    }
}
