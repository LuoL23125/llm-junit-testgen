package edu.neu.testgen;

import java.util.function.LongSupplier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class TokenBucketRateLimiterTest {

    private static final class FakeClock implements LongSupplier {
        private long nanos;

        FakeClock(long start) {
            this.nanos = start;
        }

        @Override
        public long getAsLong() {
            return nanos;
        }

        void advance(long delta) {
            nanos += delta;
        }

        void set(long value) {
            nanos = value;
        }
    }

    @Test
    void constructorRejectsInvalidCapacity() {
        FakeClock clock = new FakeClock(0);
        assertThrows(IllegalArgumentException.class, () -> new TokenBucketRateLimiter(0, 1, 1, clock));
        assertThrows(IllegalArgumentException.class, () -> new TokenBucketRateLimiter(-1, 1, 1, clock));
    }

    @Test
    void constructorRejectsInvalidRefillTokens() {
        FakeClock clock = new FakeClock(0);
        assertThrows(IllegalArgumentException.class, () -> new TokenBucketRateLimiter(1, 0, 1, clock));
        assertThrows(IllegalArgumentException.class, () -> new TokenBucketRateLimiter(1, -1, 1, clock));
    }

    @Test
    void constructorRejectsInvalidRefillPeriod() {
        FakeClock clock = new FakeClock(0);
        assertThrows(IllegalArgumentException.class, () -> new TokenBucketRateLimiter(1, 1, 0, clock));
        assertThrows(IllegalArgumentException.class, () -> new TokenBucketRateLimiter(1, 1, -1, clock));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class, () -> new TokenBucketRateLimiter(1, 1, 1, null));
    }

    @Test
    void startsFull() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);
        assertEquals(5, limiter.availableTokens());
        assertEquals(5, limiter.capacity());
    }

    @Test
    void tryAcquireConsumesTokens() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
        assertTrue(limiter.tryAcquire());
        assertEquals(2, limiter.availableTokens());
        assertTrue(limiter.tryAcquire());
        assertEquals(1, limiter.availableTokens());
        assertTrue(limiter.tryAcquire());
        assertEquals(0, limiter.availableTokens());
        assertFalse(limiter.tryAcquire());
        assertEquals(0, limiter.availableTokens());
    }

    @Test
    void tryAcquireIsAllOrNothing() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertTrue(limiter.tryAcquire(3));
        assertEquals(2, limiter.availableTokens());
        assertFalse(limiter.tryAcquire(3));
        assertEquals(2, limiter.availableTokens());
        assertTrue(limiter.tryAcquire(2));
        assertEquals(0, limiter.availableTokens());
    }

    @Test
    void tryAcquireRejectsInvalidPermits() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(-1));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(6));
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void nanosUntilAvailableRejectsInvalidPermits() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(-1));
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(6));
    }

    @Test
    void refillIsDiscreteAndKeepsLeftoverTime() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        assertEquals(0, limiter.availableTokens());

        clock.advance(99);
        assertEquals(0, limiter.availableTokens());

        clock.advance(1);
        assertEquals(2, limiter.availableTokens());

        clock.advance(50);
        assertEquals(2, limiter.availableTokens());

        clock.advance(50);
        assertEquals(4, limiter.availableTokens());
    }

    @Test
    void refillAddsMultiplePeriodsAtOnce() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.advance(350);
        assertEquals(3, limiter.availableTokens());
    }

    @Test
    void refillDoesNotExceedCapacity() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 10, 100, clock);
        assertTrue(limiter.tryAcquire(5));
        assertEquals(0, limiter.availableTokens());
        clock.advance(100);
        assertEquals(5, limiter.availableTokens());
        clock.advance(100);
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void backwardsClockDoesNotRefillAndDoesNotChangeReference() {
        FakeClock clock = new FakeClock(1000);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertTrue(limiter.tryAcquire(5));
        assertEquals(0, limiter.availableTokens());

        clock.set(900);
        assertEquals(0, limiter.availableTokens());

        clock.set(1000);
        assertEquals(0, limiter.availableTokens());

        clock.set(1099);
        assertEquals(0, limiter.availableTokens());

        clock.set(1100);
        assertEquals(1, limiter.availableTokens());
    }

    @Test
    void nanosUntilAvailableWhenTokensAvailable() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertEquals(0, limiter.nanosUntilAvailable(1));
        assertEquals(0, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableComputesTime() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        assertEquals(0, limiter.availableTokens());

        assertEquals(100, limiter.nanosUntilAvailable(1));
        assertEquals(100, limiter.nanosUntilAvailable(2));
        assertEquals(200, limiter.nanosUntilAvailable(3));
        assertEquals(200, limiter.nanosUntilAvailable(4));
        assertEquals(300, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableAccountsForElapsedInCurrentPeriod() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        clock.advance(100);
        assertEquals(2, limiter.availableTokens());

        clock.advance(40);
        assertEquals(60, limiter.nanosUntilAvailable(3));
        assertEquals(0, limiter.nanosUntilAvailable(2));
        assertEquals(160, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableDoesNotConsumeTokens() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        limiter.nanosUntilAvailable(5);
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void capacityOneWorks() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1, 100, clock);
        assertEquals(1, limiter.availableTokens());
        assertTrue(limiter.tryAcquire(1));
        assertFalse(limiter.tryAcquire(1));
        assertEquals(100, limiter.nanosUntilAvailable(1));
        clock.advance(100);
        assertTrue(limiter.tryAcquire(1));
    }

    @Test
    void refillTokensLargerThanCapacityStillCapsAtCapacity() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 10, 100, clock);
        assertTrue(limiter.tryAcquire(3));
        clock.advance(100);
        assertEquals(3, limiter.availableTokens());
    }

    @Test
    void refillSaturatesWithHugeElapsedTime() {
        FakeClock clock = new FakeClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertTrue(limiter.tryAcquire(5));
        clock.set(Long.MAX_VALUE - 1);
        assertEquals(5, limiter.availableTokens());
    }
}
