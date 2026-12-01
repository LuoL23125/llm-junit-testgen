package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.*;

class TokenBucketRateLimiterTest {

    static final class MutableClock implements LongSupplier {
        long timeNanos;

        MutableClock(long initial) {
            this.timeNanos = initial;
        }

        @Override
        public long getAsLong() {
            return timeNanos;
        }

        void advance(long delta) {
            timeNanos += delta;
        }

        void set(long t) {
            timeNanos = t;
        }
    }

    private static TokenBucketRateLimiter limiter(long capacity, long refillTokens, long period, MutableClock clock) {
        return new TokenBucketRateLimiter(capacity, refillTokens, period, clock);
    }

    // --- constructor validation ---

    @Test
    void constructorStartsFull() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        assertEquals(10, l.availableTokens());
        assertEquals(10, l.capacity());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -10, Long.MIN_VALUE})
    void constructorRejectsInvalidCapacity(long cap) {
        MutableClock clock = new MutableClock(0);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(cap, 1, 100, clock));
        assertTrue(ex.getMessage().contains("capacity"));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void constructorRejectsInvalidRefillTokens(long refill) {
        MutableClock clock = new MutableClock(0);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(10, refill, 100, clock));
        assertTrue(ex.getMessage().contains("refillTokens"));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void constructorRejectsInvalidPeriod(long period) {
        MutableClock clock = new MutableClock(0);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(10, 1, period, clock));
        assertTrue(ex.getMessage().contains("refillPeriodNanos"));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class,
                () -> new TokenBucketRateLimiter(10, 1, 100, null));
    }

    // --- permits validation ---

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -5})
    void tryAcquireRejectsLessThanOne(long permits) {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(permits));
    }

    @Test
    void tryAcquireRejectsGreaterThanCapacity() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(5, 1, 100, clock);
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(6));
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(10));
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(Long.MAX_VALUE));
    }

    @Test
    void tryAcquireNoArgRejectsWhenCapacityIsTheLimitButStillWorksForOne() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(1, 1, 100, clock);
        assertTrue(l.tryAcquire());
        assertFalse(l.tryAcquire());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void nanosUntilAvailableRejectsLessThanOne(long permits) {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        assertThrows(IllegalArgumentException.class, () -> l.nanosUntilAvailable(permits));
    }

    @Test
    void nanosUntilAvailableRejectsGreaterThanCapacity() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(5, 1, 100, clock);
        assertThrows(IllegalArgumentException.class, () -> l.nanosUntilAvailable(6));
    }

    // --- normal acquire behavior ---

    @Test
    void tryAcquireSingleDecrements() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        assertTrue(l.tryAcquire());
        assertEquals(9, l.availableTokens());
    }

    @Test
    void tryAcquireMultiplePermits() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        assertTrue(l.tryAcquire(4));
        assertEquals(6, l.availableTokens());
        assertTrue(l.tryAcquire(6));
        assertEquals(0, l.availableTokens());
    }

    @Test
    void tryAcquireAllOrNothing() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        assertTrue(l.tryAcquire(8));
        assertEquals(2, l.availableTokens());
        assertFalse(l.tryAcquire(3));
        assertEquals(2, l.availableTokens(), "failed acquire must not consume");
        assertTrue(l.tryAcquire(2));
        assertEquals(0, l.availableTokens());
    }

    @Test
    void tryAcquireNoArgEquivalentToOne() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(3, 1, 100, clock);
        assertTrue(l.tryAcquire());
        assertTrue(l.tryAcquire());
        assertTrue(l.tryAcquire());
        assertFalse(l.tryAcquire());
    }

    // --- refill discrete ---

    @Test
    void refillDoesNotHappenBeforePeriod() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        assertTrue(l.tryAcquire(10));
        assertEquals(0, l.availableTokens());
        clock.advance(99);
        assertEquals(0, l.availableTokens());
        assertFalse(l.tryAcquire(1));
    }

    @Test
    void refillSinglePeriod() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 2, 100, clock);
        l.tryAcquire(10);
        clock.advance(100);
        assertEquals(2, l.availableTokens());
    }

    @Test
    void refillMultiplePeriods() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 2, 100, clock);
        l.tryAcquire(10);
        clock.advance(350);
        // 3 periods = 6 tokens
        assertEquals(6, l.availableTokens());
    }

    @Test
    void refillPartialPeriodKeptExampleFromJavadoc() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        l.tryAcquire(10);
        assertEquals(0, l.availableTokens());

        clock.advance(150);
        assertEquals(1, l.availableTokens(), "150ns with 100ns period should add 1 batch");
        assertTrue(l.tryAcquire(1));
        assertEquals(0, l.availableTokens());

        // lastRefill is at 100, now is 150, 50ns leftover kept
        clock.advance(50); // now 200
        assertEquals(1, l.availableTokens(), "another 50ns should complete next period");
    }

    @Test
    void refillKeepsLeftoverAcrossCalls() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        l.tryAcquire(10);

        clock.advance(90);
        assertEquals(0, l.availableTokens());
        clock.advance(20); // total 110, 1 period, 10 leftover
        assertEquals(1, l.availableTokens());
        clock.advance(90); // now 200, 10+90=100 -> another period
        assertEquals(2, l.availableTokens());
    }

    @Test
    void refillNeverExceedsCapacity() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(5, 10, 100, clock);
        assertEquals(5, l.availableTokens());
        clock.advance(1000);
        assertEquals(5, l.availableTokens());
        l.tryAcquire(1);
        assertEquals(4, l.availableTokens());
        clock.advance(100);
        assertEquals(5, l.availableTokens(), "should cap at capacity even if refillTokens > capacity");
    }

    @Test
    void refillHappensLazilyOnAllPublicMethods() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        l.tryAcquire(10);
        clock.advance(100);

        // availableTokens triggers refill
        assertEquals(1, l.availableTokens());

        l.tryAcquire(1); // consume
        clock.advance(100);

        // tryAcquire triggers refill
        assertTrue(l.tryAcquire(1));

        clock.advance(100);
        // nanosUntilAvailable also triggers refill
        assertEquals(0, l.nanosUntilAvailable(1));
    }

    // --- clock backwards ---

    @Test
    void clockBackwardsAddsNothingAndDoesNotMoveReference() {
        MutableClock clock = new MutableClock(1000);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        l.tryAcquire(10);
        assertEquals(0, l.availableTokens());

        clock.set(500); // backwards
        assertEquals(0, l.availableTokens(), "backwards clock must not add tokens");

        clock.set(1000); // back to original reference, no full period elapsed
        assertEquals(0, l.availableTokens());

        clock.set(1100); // now 100ns after original lastRefill (which was 1000)
        assertEquals(1, l.availableTokens(), "refill should resume after clock passes reference");
    }

    @Test
    void clockBackwardsMultipleTimes() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 5, 100, clock);
        l.tryAcquire(10);
        clock.advance(250);
        assertEquals(10, l.availableTokens()); // capped: 2 periods *5 =10 but capacity 10
        l.tryAcquire(10);
        clock.set(100); // backwards from 250 to 100
        assertEquals(0, l.availableTokens());
        clock.advance(150); // to 250 again
        // lastRefill was at 200 after previous refill (250/100=2 periods -> lastRefill=200)
        // Wait: after refill at 250, lastRefill=200. So advancing from 100 to 250:
        // now=250, lastRefill=200, elapsed=50 -> no refill
        // Actually after first refill: start 0, now 250, periods 2, lastRefill 200
        // After going backwards, lastRefill stays 200, so at 250 again elapsed 50 -> 0
        // So we expect 0, then at 300 expect 5
        assertEquals(0, l.availableTokens());
        clock.set(300);
        assertEquals(5, l.availableTokens());
    }

    // --- nanosUntilAvailable ---

    @Test
    void nanosUntilAvailableZeroWhenAvailable() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 2, 100, clock);
        assertEquals(0, l.nanosUntilAvailable(5));
        assertEquals(0, l.nanosUntilAvailable(10));
        l.tryAcquire(5);
        assertEquals(0, l.nanosUntilAvailable(5));
        assertEquals(0, l.nanosUntilAvailable(1));
    }

    @Test
    void nanosUntilAvailableCalculationExact() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        l.tryAcquire(10);
        assertEquals(0, l.availableTokens());

        assertEquals(100, l.nanosUntilAvailable(1));
        assertEquals(300, l.nanosUntilAvailable(3));
        assertEquals(1000, l.nanosUntilAvailable(10));
    }

    @Test
    void nanosUntilAvailableWithCeilingDivision() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 3, 100, clock);
        l.tryAcquire(10); // 0 left
        // need 4 tokens, refill 3 per period -> 2 periods -> 200ns
        assertEquals(200, l.nanosUntilAvailable(4));
        // need 5 tokens -> ceil(5/3)=2 -> 200
        assertEquals(200, l.nanosUntilAvailable(5));
        // need 6 tokens -> exactly 2 periods
        assertEquals(200, l.nanosUntilAvailable(6));
        // need 7 -> ceil(7/3)=3 -> 300
        assertEquals(300, l.nanosUntilAvailable(7));
    }

    @Test
    void nanosUntilAvailableSubtractsElapsedInCurrentPeriod() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        l.tryAcquire(10);
        clock.advance(40);
        // missing 1 token, 1 period needed =100, elapsed 40 => 60 remaining
        assertEquals(60, l.nanosUntilAvailable(1));

        clock.advance(10); // elapsed 50
        assertEquals(50, l.nanosUntilAvailable(1));
    }

    @Test
    void nanosUntilAvailableWithPartialAndMissing() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 2, 100, clock);
        l.tryAcquire(10); // 0
        clock.advance(150); // 1 period added (2 tokens), elapsed 50 in current period
        assertEquals(2, l.availableTokens());
        // need 3 tokens, have 2, missing 1 -> 1 period needed =100, elapsed 50 => 50
        assertEquals(50, l.nanosUntilAvailable(3));
    }

    @Test
    void nanosUntilAvailableAfterClockBackwards() {
        MutableClock clock = new MutableClock(1000);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        l.tryAcquire(10);
        clock.set(900); // backwards
        // clock.getAsLong() - lastRefill = 900-1000 = -100, max(0, ...) =0
        // missing 1 => 1*100 -0 =100
        assertEquals(100, l.nanosUntilAvailable(1));
    }

    // --- saturation / overflow protection ---

    @Test
    void saturationOnHugeElapsedDoesNotOverflowAndFills() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 1, 100, clock);
        l.tryAcquire(10);
        assertEquals(0, l.availableTokens());
        // Simulate very long time passing - would overflow if periods*refillTokens computed
        clock.advance(Long.MAX_VALUE / 2);
        assertEquals(10, l.availableTokens());
        assertTrue(l.tryAcquire(10));
    }

    @Test
    void saturationWithLargeRefillTokens() {
        MutableClock clock = new MutableClock(0);
        // refillTokens large, periods huge
        TokenBucketRateLimiter l = limiter(5, Long.MAX_VALUE / 2, 1, clock);
        l.tryAcquire(5);
        clock.advance(100);
        // should not overflow, should just fill to capacity
        assertEquals(5, l.availableTokens());
    }

    // --- complex sequences ---

    @Test
    void sequenceAcquireRefillAcquire() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(10, 5, 100, clock);

        assertTrue(l.tryAcquire(6));
        assertEquals(4, l.availableTokens());

        clock.advance(50);
        assertFalse(l.tryAcquire(5));
        assertEquals(4, l.availableTokens());

        clock.advance(50); // 100 total -> refill 5
        assertEquals(9, l.availableTokens());
        assertTrue(l.tryAcquire(9));
        assertEquals(0, l.availableTokens());
    }

    @Test
    void initialClockCanBeNonZero() {
        MutableClock clock = new MutableClock(1_000_000_000L);
        TokenBucketRateLimiter l = limiter(5, 1, 1_000_000L, clock);
        assertEquals(5, l.availableTokens());
        l.tryAcquire(5);
        clock.advance(2_500_000L);
        assertEquals(2, l.availableTokens());
    }

    @Test
    void capacityOneEdge() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(1, 1, 10, clock);
        assertTrue(l.tryAcquire());
        assertFalse(l.tryAcquire());
        assertEquals(1, l.nanosUntilAvailable(1));
        clock.advance(9);
        assertEquals(1, l.nanosUntilAvailable(1));
        assertFalse(l.tryAcquire());
        clock.advance(1);
        assertTrue(l.tryAcquire());
    }

    @Test
    void refillTokensGreaterThanCapacityCapsCorrectly() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter l = limiter(3, 10, 100, clock);
        l.tryAcquire(3);
        clock.advance(100);
        assertEquals(3, l.availableTokens());
    }
}
