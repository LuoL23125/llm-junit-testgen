package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TokenBucketRateLimiterTest {

    private AtomicLong now;

    @BeforeEach
    void setUp() {
        now = new AtomicLong(1_000L);
    }

    private TokenBucketRateLimiter limiter(long capacity, long refillTokens, long period) {
        return new TokenBucketRateLimiter(capacity, refillTokens, period, now::get);
    }

    // ---------- Constructor ----------

    @Test
    void constructorRejectsCapacityBelowOne() {
        assertThrows(IllegalArgumentException.class, () -> limiter(0, 1, 100));
        assertThrows(IllegalArgumentException.class, () -> limiter(-5, 1, 100));
    }

    @Test
    void constructorRejectsRefillTokensBelowOne() {
        assertThrows(IllegalArgumentException.class, () -> limiter(5, 0, 100));
        assertThrows(IllegalArgumentException.class, () -> limiter(5, -1, 100));
    }

    @Test
    void constructorRejectsRefillPeriodBelowOne() {
        assertThrows(IllegalArgumentException.class, () -> limiter(5, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> limiter(5, 1, -100));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class,
                () -> new TokenBucketRateLimiter(5, 1, 100, null));
    }

    @Test
    void constructorAcceptsMinimumValues() {
        TokenBucketRateLimiter l = limiter(1, 1, 1);
        assertEquals(1, l.capacity());
        assertEquals(1, l.availableTokens());
    }

    @Test
    void startsFull() {
        TokenBucketRateLimiter l = limiter(10, 2, 100);
        assertEquals(10, l.availableTokens());
        assertEquals(10, l.capacity());
    }

    // ---------- tryAcquire ----------

    @Test
    void tryAcquireConsumesOneToken() {
        TokenBucketRateLimiter l = limiter(3, 1, 100);
        assertTrue(l.tryAcquire());
        assertEquals(2, l.availableTokens());
    }

    @Test
    void tryAcquireFailsWhenEmpty() {
        TokenBucketRateLimiter l = limiter(2, 1, 100);
        assertTrue(l.tryAcquire());
        assertTrue(l.tryAcquire());
        assertFalse(l.tryAcquire());
        assertEquals(0, l.availableTokens());
    }

    @Test
    void tryAcquireMultiplePermits() {
        TokenBucketRateLimiter l = limiter(10, 1, 100);
        assertTrue(l.tryAcquire(4));
        assertEquals(6, l.availableTokens());
        assertTrue(l.tryAcquire(6));
        assertEquals(0, l.availableTokens());
    }

    @Test
    void tryAcquireIsAllOrNothing() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(3));
        assertFalse(l.tryAcquire(4));
        assertEquals(2, l.availableTokens());
    }

    @Test
    void tryAcquireFullCapacity() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        assertEquals(0, l.availableTokens());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100, 6, 7, Long.MAX_VALUE, Long.MIN_VALUE})
    void tryAcquireRejectsInvalidPermits(long permits) {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(permits));
        assertEquals(5, l.availableTokens());
    }

    // ---------- Refill ----------

    @Test
    void noRefillBeforeFullPeriod() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        now.addAndGet(99);
        assertEquals(0, l.availableTokens());
    }

    @Test
    void refillsExactlyAtPeriodBoundary() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        now.addAndGet(100);
        assertEquals(1, l.availableTokens());
    }

    @Test
    void refillAddsRefillTokensPerPeriod() {
        TokenBucketRateLimiter l = limiter(10, 3, 100);
        assertTrue(l.tryAcquire(10));
        now.addAndGet(100);
        assertEquals(3, l.availableTokens());
        now.addAndGet(200);
        assertEquals(9, l.availableTokens());
    }

    @Test
    void refillIsCappedAtCapacity() {
        TokenBucketRateLimiter l = limiter(5, 2, 100);
        assertTrue(l.tryAcquire(1));
        now.addAndGet(10_000);
        assertEquals(5, l.availableTokens());
    }

    @Test
    void refillDoesNotExceedCapacityWhenFull() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        now.addAndGet(1_000);
        assertEquals(5, l.availableTokens());
    }

    @Test
    void partialPeriodRemainderIsKept() {
        TokenBucketRateLimiter l = limiter(10, 1, 100);
        assertTrue(l.tryAcquire(10));
        now.addAndGet(150);
        assertEquals(1, l.availableTokens());
        now.addAndGet(50);
        assertEquals(2, l.availableTokens());
    }

    @Test
    void remainderIsKeptAcrossMultipleQueries() {
        TokenBucketRateLimiter l = limiter(10, 1, 100);
        assertTrue(l.tryAcquire(10));
        now.addAndGet(60);
        assertEquals(0, l.availableTokens());
        now.addAndGet(60);
        assertEquals(1, l.availableTokens());
        now.addAndGet(40);
        assertEquals(1, l.availableTokens());
        now.addAndGet(10);
        assertEquals(2, l.availableTokens());
    }

    @Test
    void tryAcquireTriggersRefill() {
        TokenBucketRateLimiter l = limiter(2, 1, 100);
        assertTrue(l.tryAcquire(2));
        assertFalse(l.tryAcquire());
        now.addAndGet(100);
        assertTrue(l.tryAcquire());
        assertFalse(l.tryAcquire());
    }

    @Test
    void multiplePeriodsAtOnce() {
        TokenBucketRateLimiter l = limiter(10, 1, 100);
        assertTrue(l.tryAcquire(10));
        now.addAndGet(450);
        assertEquals(4, l.availableTokens());
    }

    @Test
    void saturatesOnHugeElapsedTimeWithoutOverflow() {
        TokenBucketRateLimiter l = limiter(1_000_000_000L, 1_000_000_000L, 1);
        assertTrue(l.tryAcquire(1_000_000_000L));
        now.set(Long.MAX_VALUE / 2);
        assertEquals(1_000_000_000L, l.availableTokens());
    }

    @Test
    void saturatesWithLargeRefillTokens() {
        TokenBucketRateLimiter l = limiter(Long.MAX_VALUE, Long.MAX_VALUE, 1);
        assertTrue(l.tryAcquire(Long.MAX_VALUE));
        now.addAndGet(5);
        assertEquals(Long.MAX_VALUE, l.availableTokens());
    }

    // ---------- Clock moving backwards ----------

    @Test
    void clockMovingBackwardsAddsNoTokens() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        now.addAndGet(-500);
        assertEquals(0, l.availableTokens());
        assertFalse(l.tryAcquire());
    }

    @Test
    void refillResumesOnceClockPassesReferenceTimeAgain() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        long start = now.get();
        now.set(start - 500);
        assertEquals(0, l.availableTokens());
        now.set(start + 99);
        assertEquals(0, l.availableTokens());
        now.set(start + 100);
        assertEquals(1, l.availableTokens());
    }

    @Test
    void backwardsClockDoesNotChangeReferenceTime() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        long start = now.get();
        now.set(start + 50);
        assertEquals(0, l.availableTokens());
        now.set(start - 1_000);
        assertEquals(0, l.availableTokens());
        now.set(start + 100);
        assertEquals(1, l.availableTokens());
    }

    // ---------- nanosUntilAvailable ----------

    @Test
    void nanosUntilAvailableIsZeroWhenAvailable() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertEquals(0, l.nanosUntilAvailable(1));
        assertEquals(0, l.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableForOneTokenWhenEmpty() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        assertEquals(100, l.nanosUntilAvailable(1));
    }

    @Test
    void nanosUntilAvailableAccountsForElapsedTimeInPeriod() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        now.addAndGet(30);
        assertEquals(70, l.nanosUntilAvailable(1));
    }

    @Test
    void nanosUntilAvailableForMultiplePeriods() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        now.addAndGet(30);
        assertEquals(370, l.nanosUntilAvailable(4));
    }

    @Test
    void nanosUntilAvailableUsesCeilingDivision() {
        TokenBucketRateLimiter l = limiter(10, 3, 100);
        assertTrue(l.tryAcquire(10));
        // missing 4 tokens, 3 per period -> 2 periods
        assertEquals(200, l.nanosUntilAvailable(4));
        // missing 3 tokens -> 1 period
        assertEquals(100, l.nanosUntilAvailable(3));
        // missing 1 token -> 1 period
        assertEquals(100, l.nanosUntilAvailable(1));
    }

    @Test
    void nanosUntilAvailableWithPartialTokens() {
        TokenBucketRateLimiter l = limiter(10, 1, 100);
        assertTrue(l.tryAcquire(10));
        now.addAndGet(250);
        // 2 tokens now, 50ns into the current period; need 5 -> 3 missing
        assertEquals(2, l.availableTokens());
        assertEquals(3 * 100 - 50, l.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableDoesNotConsumeTokens() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        l.nanosUntilAvailable(3);
        assertEquals(0, l.availableTokens());
    }

    @Test
    void nanosUntilAvailableMatchesActualAvailability() {
        TokenBucketRateLimiter l = limiter(10, 2, 100);
        assertTrue(l.tryAcquire(10));
        now.addAndGet(40);
        long wait = l.nanosUntilAvailable(5);
        now.addAndGet(wait - 1);
        assertFalse(l.tryAcquire(5));
        now.addAndGet(1);
        assertTrue(l.tryAcquire(5));
    }

    @Test
    void nanosUntilAvailableWhenClockMovedBackwards() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertTrue(l.tryAcquire(5));
        long start = now.get();
        now.set(start - 50);
        // elapsed in current period is clamped to 0
        assertEquals(100, l.nanosUntilAvailable(1));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, 6, 100, Long.MIN_VALUE})
    void nanosUntilAvailableRejectsInvalidPermits(long permits) {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> l.nanosUntilAvailable(permits));
    }

    // ---------- Misc ----------

    @Test
    void capacityReturnsConfiguredValue() {
        assertEquals(42, limiter(42, 1, 100).capacity());
    }

    @Test
    void clockIsReadAtConstructionTime() {
        now.set(5_000);
        TokenBucketRateLimiter l = limiter(3, 1, 100);
        assertTrue(l.tryAcquire(3));
        now.set(5_099);
        assertEquals(0, l.availableTokens());
        now.set(5_100);
        assertEquals(1, l.availableTokens());
    }

    @Test
    void worksWithNegativeClockValues() {
        now.set(-1_000);
        TokenBucketRateLimiter l = limiter(3, 1, 100);
        assertTrue(l.tryAcquire(3));
        now.addAndGet(100);
        assertEquals(1, l.availableTokens());
    }
}
