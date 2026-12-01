package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

// Validation suite (not an experimental baseline).
class TokenBucketRateLimiterTest {

    private final AtomicLong now = new AtomicLong(1_000);

    private TokenBucketRateLimiter limiter(long capacity, long refill, long period) {
        return new TokenBucketRateLimiter(capacity, refill, period, now::get);
    }

    @Test
    void startsFullAndAcquiresAllOrNothing() {
        TokenBucketRateLimiter l = limiter(5, 1, 100);
        assertEquals(5, l.availableTokens());
        assertTrue(l.tryAcquire(5));
        assertFalse(l.tryAcquire());
        assertTrue(l.tryAcquire(0 + 1) == false);
        now.addAndGet(300);
        assertEquals(3, l.availableTokens());
        assertFalse(l.tryAcquire(4));
        assertEquals(3, l.availableTokens());
    }

    @Test
    void keepsPartialPeriodRemainder() {
        TokenBucketRateLimiter l = limiter(10, 1, 100);
        assertTrue(l.tryAcquire(10));
        now.addAndGet(150);
        assertEquals(1, l.availableTokens());
        now.addAndGet(50);
        assertEquals(2, l.availableTokens());
    }

    @Test
    void neverExceedsCapacityAndSaturates() {
        TokenBucketRateLimiter l = limiter(3, 2, 10);
        assertTrue(l.tryAcquire(2));
        now.addAndGet(1_000_000);
        assertEquals(3, l.availableTokens());
        now.addAndGet(Long.MAX_VALUE / 4);
        assertEquals(3, l.availableTokens());
    }

    @Test
    void clockGoingBackwardsAddsNothing() {
        TokenBucketRateLimiter l = limiter(2, 1, 100);
        assertTrue(l.tryAcquire(2));
        now.addAndGet(-500);
        assertEquals(0, l.availableTokens());
        now.addAndGet(550);
        assertEquals(0, l.availableTokens());
        now.addAndGet(50);
        assertEquals(1, l.availableTokens());
    }

    @Test
    void nanosUntilAvailable() {
        TokenBucketRateLimiter l = limiter(10, 3, 100);
        assertEquals(0, l.nanosUntilAvailable(10));
        assertTrue(l.tryAcquire(10));
        now.addAndGet(40);
        assertEquals(60, l.nanosUntilAvailable(1));
        assertEquals(60, l.nanosUntilAvailable(3));
        assertEquals(160, l.nanosUntilAvailable(4));
        now.addAndGet(-100);
        assertEquals(100, l.nanosUntilAvailable(1));
    }

    @Test
    void permitBoundsAndValidation() {
        TokenBucketRateLimiter l = limiter(4, 1, 1);
        assertTrue(l.tryAcquire(4));
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(5));
        assertThrows(IllegalArgumentException.class, () -> l.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> l.nanosUntilAvailable(5));
        assertEquals(4, l.capacity());
        assertThrows(IllegalArgumentException.class, () -> limiter(0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> limiter(1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> limiter(1, 1, 0));
        assertThrows(NullPointerException.class, () -> new TokenBucketRateLimiter(1, 1, 1, null));
    }
}
