package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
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

    private AtomicLong fakeClock;

    @BeforeEach
    void setUp() {
        fakeClock = new AtomicLong(1_000_000L);
    }

    private TokenBucketRateLimiter createLimiter(long capacity, long refillTokens, long refillPeriodNanos) {
        return new TokenBucketRateLimiter(capacity, refillTokens, refillPeriodNanos, fakeClock::get);
    }

    // --- Constructor validation tests ---

    @Test
    @DisplayName("Constructor throws NullPointerException when clock is null")
    void testConstructorNullClockThrows() {
        assertThrows(NullPointerException.class, () ->
                new TokenBucketRateLimiter(10, 1, 100, null)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -100L})
    @DisplayName("Constructor throws IllegalArgumentException for non-positive capacity")
    void testConstructorInvalidCapacityThrows(long invalidCapacity) {
        assertThrows(IllegalArgumentException.class, () ->
                new TokenBucketRateLimiter(invalidCapacity, 1, 100, fakeClock::get)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -100L})
    @DisplayName("Constructor throws IllegalArgumentException for non-positive refillTokens")
    void testConstructorInvalidRefillTokensThrows(long invalidRefillTokens) {
        assertThrows(IllegalArgumentException.class, () ->
                new TokenBucketRateLimiter(10, invalidRefillTokens, 100, fakeClock::get)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -100L})
    @DisplayName("Constructor throws IllegalArgumentException for non-positive refillPeriodNanos")
    void testConstructorInvalidRefillPeriodNanosThrows(long invalidRefillPeriod) {
        assertThrows(IllegalArgumentException.class, () ->
                new TokenBucketRateLimiter(10, 1, invalidRefillPeriod, fakeClock::get)
        );
    }

    // --- Initial state and capacity ---

    @Test
    @DisplayName("Bucket starts completely full at specified capacity")
    void testInitialState() {
        TokenBucketRateLimiter limiter = createLimiter(10, 2, 100);
        assertEquals(10, limiter.capacity());
        assertEquals(10, limiter.availableTokens());
    }

    // --- tryAcquire parameter validation ---

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -50L})
    @DisplayName("tryAcquire throws IllegalArgumentException when permits < 1")
    void testTryAcquirePermitsLessThanOneThrows(long invalidPermits) {
        TokenBucketRateLimiter limiter = createLimiter(10, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(invalidPermits));
    }

    @ParameterizedTest
    @ValueSource(longs = {11L, 100L, Long.MAX_VALUE})
    @DisplayName("tryAcquire throws IllegalArgumentException when permits > capacity")
    void testTryAcquirePermitsGreaterThanCapacityThrows(long invalidPermits) {
        TokenBucketRateLimiter limiter = createLimiter(10, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(invalidPermits));
    }

    // --- nanosUntilAvailable parameter validation ---

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -50L})
    @DisplayName("nanosUntilAvailable throws IllegalArgumentException when permits < 1")
    void testNanosUntilAvailablePermitsLessThanOneThrows(long invalidPermits) {
        TokenBucketRateLimiter limiter = createLimiter(10, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(invalidPermits));
    }

    @ParameterizedTest
    @ValueSource(longs = {11L, 100L, Long.MAX_VALUE})
    @DisplayName("nanosUntilAvailable throws IllegalArgumentException when permits > capacity")
    void testNanosUntilAvailablePermitsGreaterThanCapacityThrows(long invalidPermits) {
        TokenBucketRateLimiter limiter = createLimiter(10, 1, 100);
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(invalidPermits));
    }

    // --- Normal consumption & all-or-nothing acquisition ---

    @Test
    @DisplayName("tryAcquire() defaults to 1 permit")
    void testNoArgTryAcquire() {
        TokenBucketRateLimiter limiter = createLimiter(5, 1, 100);
        assertTrue(limiter.tryAcquire());
        assertEquals(4, limiter.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire(permits) consumes exact number of permits")
    void testTryAcquireMultiPermits() {
        TokenBucketRateLimiter limiter = createLimiter(10, 1, 100);
        assertTrue(limiter.tryAcquire(4));
        assertEquals(6, limiter.availableTokens());
        assertTrue(limiter.tryAcquire(6));
        assertEquals(0, limiter.availableTokens());
    }

    @Test
    @DisplayName("tryAcquire is all-or-nothing: fails and consumes 0 if tokens insufficient")
    void testTryAcquireAllOrNothing() {
        TokenBucketRateLimiter limiter = createLimiter(5, 1, 100);
        assertTrue(limiter.tryAcquire(4));
        assertEquals(1, limiter.availableTokens());

        assertFalse(limiter.tryAcquire(2));
        assertEquals(1, limiter.availableTokens());
    }

    // --- Discrete refill behavior and partial periods ---

    @Test
    @DisplayName("Tokens do not refill before full period elapses; residual nanos roll over")
    void testDiscreteRefillAndRemainderTracking() {
        // capacity=10, 2 tokens per 100ns
        TokenBucketRateLimiter limiter = createLimiter(10, 2, 100);
        assertTrue(limiter.tryAcquire(10));
        assertEquals(0, limiter.availableTokens());

        // Advance 50ns (< 100ns period): no tokens added
        fakeClock.addAndGet(50);
        assertEquals(0, limiter.availableTokens());
        assertFalse(limiter.tryAcquire(1));

        // Advance another 100ns (total 150ns elapsed): 1 period elapsed -> 2 tokens added
        fakeClock.addAndGet(100);
        assertEquals(2, limiter.availableTokens());

        // Advance another 50ns (total 200ns elapsed): 2nd period elapsed -> 2 more tokens added
        fakeClock.addAndGet(50);
        assertEquals(4, limiter.availableTokens());
    }

    @Test
    @DisplayName("Refill never exceeds capacity (capping)")
    void testRefillCapsAtCapacity() {
        TokenBucketRateLimiter limiter = createLimiter(5, 3, 100);
        assertTrue(limiter.tryAcquire(2));
        assertEquals(3, limiter.availableTokens());

        // Advance 10 periods (would add 30 tokens, but max is 5)
        fakeClock.addAndGet(1000);
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    @DisplayName("Huge time advance handles potential integer overflow gracefully")
    void testRefillSaturatesOnLargeTimeJumpWithoutOverflow() {
        TokenBucketRateLimiter limiter = createLimiter(10, 2, 100);
        assertTrue(limiter.tryAcquire(10));
        assertEquals(0, limiter.availableTokens());

        // Advance clock by very large value
        fakeClock.addAndGet(Long.MAX_VALUE / 2);
        assertEquals(10, limiter.availableTokens());
    }

    // --- Clock moving backwards ---

    @Test
    @DisplayName("Clock moving backwards does not refill tokens and retains reference time")
    void testClockMovingBackwards() {
        TokenBucketRateLimiter limiter = createLimiter(10, 2, 100);
        assertTrue(limiter.tryAcquire(10));
        assertEquals(0, limiter.availableTokens());

        // Clock moves backwards by 200ns
        fakeClock.addAndGet(-200);
        assertEquals(0, limiter.availableTokens());

        // Clock moves back to original reference time: elapsed is 0, no refill
        fakeClock.addAndGet(200);
        assertEquals(0, limiter.availableTokens());

        // Clock passes reference time by 100ns: 1 full period refilled
        fakeClock.addAndGet(100);
        assertEquals(2, limiter.availableTokens());
    }

    // --- nanosUntilAvailable calculations ---

    @Test
    @DisplayName("nanosUntilAvailable returns 0 when enough tokens are already available")
    void testNanosUntilAvailableWhenTokensSufficient() {
        TokenBucketRateLimiter limiter = createLimiter(10, 1, 100);
        assertEquals(0L, limiter.nanosUntilAvailable(5));
        assertEquals(0L, limiter.nanosUntilAvailable(10));
    }

    @Test
    @DisplayName("nanosUntilAvailable calculates correct wait time accounting for partial periods")
    void testNanosUntilAvailableCalculations() {
        // capacity=10, 3 tokens per 100ns
        TokenBucketRateLimiter limiter = createLimiter(10, 3, 100);
        assertTrue(limiter.tryAcquire(10)); // 0 tokens remain

        // Request 1 token -> needs ceiling(1 / 3) = 1 period = 100ns
        assertEquals(100L, limiter.nanosUntilAvailable(1));

        // Request 3 tokens -> needs ceiling(3 / 3) = 1 period = 100ns
        assertEquals(100L, limiter.nanosUntilAvailable(3));

        // Request 4 tokens -> needs ceiling(4 / 3) = 2 periods = 200ns
        assertEquals(200L, limiter.nanosUntilAvailable(4));

        // Advance clock by 40ns into current period
        fakeClock.addAndGet(40);
        // For 4 tokens: 2 periods (200ns) - 40ns elapsed = 160ns remaining
        assertEquals(160L, limiter.nanosUntilAvailable(4));
        // For 1 token: 1 period (100ns) - 40ns elapsed = 60ns remaining
        assertEquals(60L, limiter.nanosUntilAvailable(1));
    }

    @Test
    @DisplayName("nanosUntilAvailable handles clock moving backwards by clamping elapsedInCurrentPeriod to 0")
    void testNanosUntilAvailableWhenClockMovesBackwards() {
        TokenBucketRateLimiter limiter = createLimiter(10, 2, 100);
        assertTrue(limiter.tryAcquire(10));

        // Clock moves backward by 50ns: elapsed is negative, Math.max(0, ...) clamps to 0
        fakeClock.addAndGet(-50);
        // Missing 2 tokens -> needs 1 period -> 100ns - 0 = 100ns
        assertEquals(100L, limiter.nanosUntilAvailable(2));
    }
}
