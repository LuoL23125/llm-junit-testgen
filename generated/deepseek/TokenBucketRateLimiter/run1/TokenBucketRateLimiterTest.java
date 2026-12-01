```java
package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.*;

class TokenBucketRateLimiterTest {

    private AtomicLong now;

    @BeforeEach
    void setUp() {
        now = new AtomicLong(0L);
    }

    private LongSupplier clock() {
        return now::get;
    }

    private TokenBucketRateLimiter newLimiter(long capacity, long refillTokens, long refillPeriodNanos) {
        return new TokenBucketRateLimiter(capacity, refillTokens, refillPeriodNanos, clock());
    }

    @Nested
    @DisplayName("Constructor validation")
    class ConstructorValidation {

        @Test
        void rejectsZeroCapacity() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(0, 1, 1, clock()));
        }

        @Test
        void rejectsNegativeCapacity() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(-5, 1, 1, clock()));
        }

        @Test
        void rejectsZeroRefillTokens() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(10, 0, 1, clock()));
        }

        @Test
        void rejectsNegativeRefillTokens() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(10, -1, 1, clock()));
        }

        @Test
        void rejectsZeroRefillPeriod() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(10, 1, 0, clock()));
        }

        @Test
        void rejectsNegativeRefillPeriod() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(10, 1, -100, clock()));
        }

        @Test
        void rejectsNullClock() {
            assertThrows(NullPointerException.class,
                    () -> new TokenBucketRateLimiter(10, 1, 1, null));
        }

        @Test
        void startsFull() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertEquals(5, limiter.availableTokens());
            assertEquals(5, limiter.capacity());
        }
    }

    @Nested
    @DisplayName("tryAcquire() and tryAcquire(long)")
    class TryAcquire {

        @Test
        void tryAcquireSingleDefaultConsumesOne() {
            TokenBucketRateLimiter limiter = newLimiter(3, 1, 100);
            assertTrue(limiter.tryAcquire());
            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire());
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void tryAcquireExactAmountSucceeds() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertTrue(limiter.tryAcquire(5));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void tryAcquireMoreThanAvailableIsAllOrNothing() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertTrue(limiter.tryAcquire(3));
            assertEquals(2, limiter.availableTokens());

            assertFalse(limiter.tryAcquire(3));
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void tryAcquireFullCapacitySucceeds() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 50);
            assertTrue(limiter.tryAcquire(10));
            assertFalse(limiter.tryAcquire(1));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -100L})
        void tryAcquireRejectsNonPositivePermits(long permits) {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(permits));
        }

        @Test
        void tryAcquireRejectsPermitsGreaterThanCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(6));
        }

        @Test
        void tryAcquireRejectionDoesNotConsumeTokens() {
            TokenBucketRateLimiter limiter = newLimiter(2, 1, 100);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(3));
            assertEquals(2, limiter.availableTokens());
        }
    }

    @Nested
    @DisplayName("Refill behavior")
    class Refill {

        @Test
        void refillsAfterExactlyOnePeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));
            assertEquals(0, limiter.availableTokens());

            now.addAndGet(100);
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void doesNotRefillBeforeFullPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(99);
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void multiplePeriodsAddMultipleBatches() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(350);
            assertEquals(6, limiter.availableTokens());
        }

        @Test
        void keepsLeftoverTimeFromPartialPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(150);
            assertEquals(1, limiter.availableTokens());

            now.addAndGet(50);
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void refillNeverExceedsCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(5, 2, 100);
            assertTrue(limiter.tryAcquire(5));
            assertEquals(0, limiter.availableTokens());

            now.addAndGet(100_000);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void noRefillWhenFullAtStart() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            now.addAndGet(1_000);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void saturationOnVeryLongElapsedTime() {
            TokenBucketRateLimiter limiter = newLimiter(100, 3, 1);
            assertTrue(limiter.tryAcquire(100));

            // Extremely long elapsed time that would overflow naive multiplication.
            now.addAndGet(Long.MAX_VALUE / 2);
            assertEquals(100, limiter.availableTokens());
        }

        @Test
        void refillOccursOnAvailableTokens() {
            TokenBucketRateLimiter limiter = newLimiter(10, 3, 100);
            assertTrue(limiter.tryAcquire(10));
            assertEquals(0, limiter.availableTokens());

            now.addAndGet(200);
            assertEquals(6, limiter.availableTokens());
        }

        @Test
        void refillOccursOnNanosUntilAvailable() {
            TokenBucketRateLimiter limiter = newLimiter(10, 3, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(200);
            assertEquals(0, limiter.nanosUntilAvailable(6));
        }
    }

    @Nested
    @DisplayName("Clock moving backwards")
    class BackwardsClock {

        @Test
        void noRefillWhenClockMovesBackwards() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertTrue(limiter.tryAcquire(5));
            assertEquals(0, limiter.availableTokens());

            now.addAndGet(-500);
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void referenceTimeUnchangedAfterBackwardsClock() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertTrue(limiter.tryAcquire(5));

            now.addAndGet(50);
            assertEquals(0, limiter.availableTokens());

            // Move backwards; reference time should remain at 0.
            now.set(-1000);
            assertEquals(0, limiter.availableTokens());

            // Advance past the original reference time plus one period.
            now.set(100);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void refillResumesAfterClockPassesReference() {
            TokenBucketRateLimiter limiter = newLimiter(5, 2, 100);
            assertTrue(limiter.tryAcquire(5));

            now.set(200);
            assertEquals(4, limiter.availableTokens());

            now.set(50);
            assertEquals(4, limiter.availableTokens());

            now.set(300);
            assertEquals(5, limiter.availableTokens());
        }
    }

    @Nested
    @DisplayName("nanosUntilAvailable")
    class NanosUntilAvailable {

        @Test
        void returnsZeroWhenTokensAvailable() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertEquals(0, limiter.nanosUntilAvailable(1));
            assertEquals(0, limiter.nanosUntilAvailable(5));
        }

        @Test
        void returnsZeroAfterRefill() {
            TokenBucketRateLimiter limiter = newLimiter(5, 2, 100);
            assertTrue(limiter.tryAcquire(5));

            now.addAndGet(200);
            assertEquals(0, limiter.nanosUntilAvailable(4));
        }

        @Test
        void computesTimeForOneMissingToken() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertTrue(limiter.tryAcquire(5));
            assertEquals(100, limiter.nanosUntilAvailable(1));
        }

        @Test
        void computesTimeForMultiplePeriods() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));

            // Need 6 tokens, 2 per period => 3 periods.
            assertEquals(300, limiter.nanosUntilAvailable(6));
        }

        @Test
        void accountsForElapsedTimeInCurrentPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(50);
            // Need 2 tokens => 1 period, but 50 ns already elapsed.
            assertEquals(50, limiter.nanosUntilAvailable(2));
        }

        @Test
        void ceilingDivisionOfMissingTokens() {
            TokenBucketRateLimiter limiter = newLimiter(10, 3, 100);
            assertTrue(limiter.tryAcquire(10));

            // Need 3 tokens, 3 per period => exactly 1 period.
            assertEquals(100, limiter.nanosUntilAvailable(3));

            // Need 4 tokens, 3 per period => 2 periods.
            assertEquals(200, limiter.nanosUntilAvailable(4));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -50L})
        void rejectsNonPositivePermits(long permits) {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(permits));
        }

        @Test
        void rejectsPermitsGreaterThanCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 100);
            assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(6));
        }
    }

    @Nested
    @DisplayName("capacity()")
    class CapacityAccessor {

        @Test
        void returnsConfiguredCapacity() {
            assertEquals(7, newLimiter(7, 1, 100).capacity());
            assertEquals(1, newLimiter(1, 1, 1).capacity());
            assertEquals(Long.MAX_VALUE, newLimiter(Long.MAX_VALUE, 1, 1).capacity());
        }
    }

    @Nested
    @DisplayName("Integration scenarios")
    class IntegrationScenarios {

        @Test
        void steadyConsumptionWithRefill() {
            TokenBucketRateLimiter limiter = newLimiter(3, 1, 100);

            assertTrue(limiter.tryAcquire());
            assertTrue(limiter.tryAcquire());
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());

            now.addAndGet(100);
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());

            now.addAndGet(100);
            assertTrue(limiter.tryAcquire());
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void batchAcquisitionAfterIdlePeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10, 5, 1000);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(2000);
            assertEquals(10, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(10));
            assertFalse(limiter.tryAcquire(1));
        }

        @Test
        void largeRefillTokensRelativeToCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(5, 100, 100);
            assertTrue(limiter.tryAcquire(5));

            now.addAndGet(100);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void singleTokenCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(1, 1, 10);
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());

            now.addAndGet(10);
            assertTrue(limiter.tryAcquire());
        }
    }
}
```
