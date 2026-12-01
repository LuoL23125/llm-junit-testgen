package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for {@link TokenBucketRateLimiter}. Uses a hand-rolled mutable clock so that
 * refill behavior can be exercised without sleeping.
 */
class TokenBucketRateLimiterTest {

    /** Mutable nanosecond clock shared by the limiter under test. */
    private long[] now;
    private LongSupplier clock;

    @BeforeEach
    void setUp() {
        now = new long[]{0L};
        clock = () -> now[0];
    }

    private TokenBucketRateLimiter newLimiter(long capacity, long refillTokens, long refillPeriodNanos) {
        return new TokenBucketRateLimiter(capacity, refillTokens, refillPeriodNanos, clock);
    }

    // ------------------------------------------------------------------
    // Construction / argument validation
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Construction")
    class Construction {

        @ParameterizedTest
        @ValueSource(longs = {-100L, -1L, 0L})
        void rejectsNonPositiveCapacity(long capacity) {
            assertThrows(IllegalArgumentException.class,
                    () -> newLimiter(capacity, 1L, 1L));
        }

        @ParameterizedTest
        @ValueSource(longs = {-5L, -1L, 0L})
        void rejectsNonPositiveRefillTokens(long refillTokens) {
            assertThrows(IllegalArgumentException.class,
                    () -> newLimiter(10L, refillTokens, 1L));
        }

        @ParameterizedTest
        @ValueSource(longs = {-7L, -1L, 0L})
        void rejectsNonPositiveRefillPeriod(long refillPeriodNanos) {
            assertThrows(IllegalArgumentException.class,
                    () -> newLimiter(10L, 1L, refillPeriodNanos));
        }

        @Test
        void rejectsNullClock() {
            assertThrows(NullPointerException.class,
                    () -> new TokenBucketRateLimiter(1L, 1L, 1L, null));
        }

        @Test
        void acceptsMinimumValidArguments() {
            assertNotNull(new TokenBucketRateLimiter(1L, 1L, 1L, clock));
        }

        @Test
        void reportsCapacity() {
            assertEquals(42L, newLimiter(42L, 1L, 1L).capacity());
        }
    }

    // ------------------------------------------------------------------
    // Initial state
    // ------------------------------------------------------------------

    @Test
    void startsFull() {
        TokenBucketRateLimiter limiter = newLimiter(5L, 1L, 100L);
        assertEquals(5L, limiter.availableTokens());
    }

    // ------------------------------------------------------------------
    // tryAcquire
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("tryAcquire")
    class TryAcquire {

        @Test
        void defaultAcquireConsumesOneToken() {
            TokenBucketRateLimiter limiter = newLimiter(3L, 1L, 100L);
            assertTrue(limiter.tryAcquire());
            assertEquals(2L, limiter.availableTokens());
        }

        @Test
        void acquiresUpToCapacityExactly() {
            TokenBucketRateLimiter limiter = newLimiter(5L, 1L, 100L);
            assertTrue(limiter.tryAcquire(5L));
            assertEquals(0L, limiter.availableTokens());
        }

        @Test
        void isAllOrNothingWhenInsufficientTokens() {
            TokenBucketRateLimiter limiter = newLimiter(5L, 1L, 100L);
            assertTrue(limiter.tryAcquire(3L));
            assertEquals(2L, limiter.availableTokens());

            assertFalse(limiter.tryAcquire(3L));
            assertEquals(2L, limiter.availableTokens());

            assertTrue(limiter.tryAcquire(2L));
            assertEquals(0L, limiter.availableTokens());

            assertFalse(limiter.tryAcquire());
            assertEquals(0L, limiter.availableTokens());
        }

        @Test
        void canAcquireOneAtATimeUntilEmpty() {
            TokenBucketRateLimiter limiter = newLimiter(3L, 1L, 100L);
            assertTrue(limiter.tryAcquire());
            assertTrue(limiter.tryAcquire());
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());
            assertEquals(0L, limiter.availableTokens());
        }

        @ParameterizedTest
        @ValueSource(longs = {-1L, 0L, 6L, 100L})
        void rejectsPermitsOutsideRange(long permits) {
            TokenBucketRateLimiter limiter = newLimiter(5L, 1L, 100L);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(permits));
            // Nothing must have been consumed by the failed call.
            assertEquals(5L, limiter.availableTokens());
        }

        @Test
        void rejectsZeroPermits() {
            TokenBucketRateLimiter limiter = newLimiter(5L, 1L, 100L);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(0L));
        }

        @Test
        void rejectsPermitsGreaterThanCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(2L, 1L, 100L);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(3L));
        }
    }

    // ------------------------------------------------------------------
    // Refill behavior
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Refill")
    class Refill {

        @Test
        void noRefillBeforeOneFullPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10L, 2L, 100L);
            assertTrue(limiter.tryAcquire(10L));

            now[0] = 99L;
            assertEquals(0L, limiter.availableTokens());

            now[0] = 100L;
            assertEquals(2L, limiter.availableTokens());
        }

        @Test
        void refillsOneBatchPerElapsedPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10L, 2L, 100L);
            assertTrue(limiter.tryAcquire(10L));

            now[0] = 350L; // 3 full periods
            assertEquals(6L, limiter.availableTokens());
        }

        @Test
        void keepsLeftoverTimeFromPartialPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10L, 1L, 100L);
            assertTrue(limiter.tryAcquire(10L));

            now[0] = 150L; // one batch, 50ns left over
            assertEquals(1L, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(1L));
            assertEquals(0L, limiter.availableTokens());

            now[0] = 200L; // the leftover 50ns plus 50ns more completes the next period
            assertEquals(1L, limiter.availableTokens());
        }

        @Test
        void neverExceedsCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(5L, 3L, 100L);
            assertTrue(limiter.tryAcquire(5L));

            now[0] = 100L; // +3 -> 3
            assertEquals(3L, limiter.availableTokens());

            now[0] = 200L; // +3 would be 6, capped at 5
            assertEquals(5L, limiter.availableTokens());
        }

        @Test
        void saturatesWhenVeryLongTimePasses() {
            TokenBucketRateLimiter limiter = newLimiter(10L, 3L, 100L);
            assertTrue(limiter.tryAcquire(10L));

            now[0] = 1_000_000L;
            assertEquals(10L, limiter.availableTokens());
        }

        @Test
        void doesNotRefillWhenClockMovesBackwards() {
            TokenBucketRateLimiter limiter = newLimiter(5L, 1L, 100L);
            assertTrue(limiter.tryAcquire(5L));

            now[0] = -500L; // far in the past
            assertEquals(0L, limiter.availableTokens());

            now[0] = 50L; // still short of a full period since the reference time (0)
            assertEquals(0L, limiter.availableTokens());

            now[0] = 100L; // reference time was never moved, so this is one full period
            assertEquals(1L, limiter.availableTokens());
        }

        @Test
        void refillOccursLazilyInsideTryAcquire() {
            TokenBucketRateLimiter limiter = newLimiter(4L, 2L, 100L);
            assertTrue(limiter.tryAcquire(4L));
            assertFalse(limiter.tryAcquire());

            now[0] = 100L;
            assertTrue(limiter.tryAcquire(2L));
            assertEquals(0L, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------
    // nanosUntilAvailable
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("nanosUntilAvailable")
    class NanosUntilAvailable {

        @Test
        void zeroWhenTokensAreAlreadyAvailable() {
            TokenBucketRateLimiter limiter = newLimiter(5L, 1L, 100L);
            assertEquals(0L, limiter.nanosUntilAvailable(1L));
            assertEquals(0L, limiter.nanosUntilAvailable(5L));
        }

        @Test
        void oneFullPeriodWhenEmptyAndOnePermitRequested() {
            TokenBucketRateLimiter limiter = newLimiter(10L, 2L, 100L);
            assertTrue(limiter.tryAcquire(10L));
            assertEquals(100L, limiter.nanosUntilAvailable(1L));
        }

        @Test
        void accountsForMultiplePeriods() {
            TokenBucketRateLimiter limiter = newLimiter(10L, 2L, 100L);
            assertTrue(limiter.tryAcquire(10L));
            assertEquals(500L, limiter.nanosUntilAvailable(10L));
        }

        @Test
        void subtractsTimeAlreadyElapsedInCurrentPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10L, 2L, 100L);
            assertTrue(limiter.tryAcquire(10L));

            now[0] = 50L;
            assertEquals(50L, limiter.nanosUntilAvailable(1L));

            now[0] = 150L; // refills 2 tokens, reference time moves to 100
            assertEquals(2L, limiter.availableTokens());
            // needs 8 more tokens -> 4 periods from t=100 => t=500, minus 50 already elapsed
            assertEquals(350L, limiter.nanosUntilAvailable(10L));
        }

        @Test
        void zeroAfterWaitingForRefill() {
            TokenBucketRateLimiter limiter = newLimiter(3L, 1L, 100L);
            assertTrue(limiter.tryAcquire(3L));

            now[0] = 100L;
            assertEquals(0L, limiter.nanosUntilAvailable(1L));
        }

        @ParameterizedTest
        @ValueSource(longs = {-3L, 0L, 11L})
        void rejectsPermitsOutsideRange(long permits) {
            TokenBucketRateLimiter limiter = newLimiter(10L, 1L, 100L);
            assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(permits));
        }
    }
}
