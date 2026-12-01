package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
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

    private AtomicLong now;

    private TokenBucketRateLimiter newLimiter(long capacity, long refillTokens, long refillPeriodNanos) {
        now = new AtomicLong(1_000L);
        return new TokenBucketRateLimiter(capacity, refillTokens, refillPeriodNanos, now::get);
    }

    @Nested
    @DisplayName("Constructor validation")
    class ConstructorValidation {

        @Test
        void rejectsZeroCapacity() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(0, 1, 1, () -> 0L));
        }

        @Test
        void rejectsNegativeCapacity() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(-5, 1, 1, () -> 0L));
        }

        @Test
        void rejectsZeroRefillTokens() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(10, 0, 1, () -> 0L));
        }

        @Test
        void rejectsNegativeRefillTokens() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(10, -3, 1, () -> 0L));
        }

        @Test
        void rejectsZeroRefillPeriod() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(10, 1, 0, () -> 0L));
        }

        @Test
        void rejectsNegativeRefillPeriod() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(10, 1, -100, () -> 0L));
        }

        @Test
        void rejectsNullClock() {
            assertThrows(NullPointerException.class,
                    () -> new TokenBucketRateLimiter(10, 1, 1, null));
        }

        @Test
        void acceptsMinimalValidArguments() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1, 1, () -> 0L);
            assertEquals(1, limiter.capacity());
            assertEquals(1, limiter.availableTokens());
        }
    }

    @Nested
    @DisplayName("Basic acquisition")
    class BasicAcquisition {

        @Test
        void startsFull() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertEquals(10, limiter.availableTokens());
        }

        @Test
        void tryAcquireSingleSucceedsWhileTokensRemain() {
            TokenBucketRateLimiter limiter = newLimiter(3, 1, 100);
            assertTrue(limiter.tryAcquire());
            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire());
            assertTrue(limiter.tryAcquire());
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void tryAcquireFailsWhenEmpty() {
            TokenBucketRateLimiter limiter = newLimiter(2, 1, 100);
            assertTrue(limiter.tryAcquire(2));
            assertFalse(limiter.tryAcquire());
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void tryAcquireMultiplePermitsSucceeds() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(7));
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void tryAcquireAllTokensSucceeds() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void tryAcquireIsAllOrNothing() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(8));
            assertFalse(limiter.tryAcquire(5));
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void capacityIsReportedCorrectly() {
            TokenBucketRateLimiter limiter = newLimiter(42, 5, 100);
            assertEquals(42, limiter.capacity());
        }
    }

    @Nested
    @DisplayName("Permit argument validation")
    class PermitValidation {

        @ParameterizedTest
        @ValueSource(longs = {-1, 0})
        void rejectsNonPositivePermits(long permits) {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(permits));
            assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(permits));
        }

        @ParameterizedTest
        @ValueSource(longs = {11, 100, Long.MAX_VALUE})
        void rejectsPermitsGreaterThanCapacity(long permits) {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(permits));
            assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(permits));
        }

        @Test
        void acceptsBoundaryPermits() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));
            assertEquals(0, limiter.availableTokens());
            limiter = newLimiter(10, 1, 100);
            assertEquals(0, limiter.nanosUntilAvailable(10));
        }
    }

    @Nested
    @DisplayName("Refill behavior")
    class RefillBehavior {

        @Test
        void refillAfterExactlyOnePeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));
            assertEquals(0, limiter.availableTokens());

            now.addAndGet(100);
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void noRefillBeforeFullPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(99);
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void multiplePeriodsAddMultipleBatches() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(300);
            assertEquals(6, limiter.availableTokens());
        }

        @Test
        void refillNeverExceedsCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(5, 2, 100);
            assertTrue(limiter.tryAcquire(1));

            now.addAndGet(10_000);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void leftoverTimeIsPreservedAcrossCalls() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(150);
            assertEquals(1, limiter.availableTokens());

            now.addAndGet(50);
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void leftoverTimeAccumulatesOverManyCalls() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));

            for (int i = 0; i < 99; i++) {
                now.incrementAndGet();
                assertEquals(0, limiter.availableTokens());
            }

            now.incrementAndGet();
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void refillIsLazyAndNotTriggeredByTimeAlone() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(500);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void hugeElapsedTimeSaturatesAtCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(1_000, 1_000, 1);
            assertTrue(limiter.tryAcquire(1_000));

            now.addAndGet(Long.MAX_VALUE / 2);
            assertEquals(1_000, limiter.availableTokens());
        }

        @Test
        void refillWithLargeRefillTokensRespectsCeilingDivisionInNanosUntilAvailable() {
            TokenBucketRateLimiter limiter = newLimiter(100, 30, 100);
            assertTrue(limiter.tryAcquire(100));

            // 100 tokens missing, 30 per period -> 4 periods needed
            long wait = limiter.nanosUntilAvailable(100);
            assertEquals(400, wait);
        }
    }

    @Nested
    @DisplayName("Clock moving backwards")
    class ClockMovingBackwards {

        @Test
        void backwardsClockDoesNotAddTokens() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(-500);
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void backwardsClockDoesNotChangeReferenceTime() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(-50);
            assertEquals(0, limiter.availableTokens());

            // Now move forward 100 from the original reference (1000), i.e. to 1100.
            now.set(1_000L + 100);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void refillResumesAfterClockPassesReference() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));

            now.set(900); // backwards
            assertEquals(0, limiter.availableTokens());

            now.set(1_000); // exactly reference, no period elapsed
            assertEquals(0, limiter.availableTokens());

            now.set(1_100); // one full period
            assertEquals(1, limiter.availableTokens());
        }
    }

    @Nested
    @DisplayName("nanosUntilAvailable")
    class NanosUntilAvailable {

        @Test
        void returnsZeroWhenTokensAvailable() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertEquals(0, limiter.nanosUntilAvailable(1));
            assertEquals(0, limiter.nanosUntilAvailable(10));
        }

        @Test
        void returnsZeroWhenExactlyEnoughTokens() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(4));
            assertEquals(0, limiter.nanosUntilAvailable(6));
        }

        @Test
        void returnsTimeForSingleMissingPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));
            assertEquals(100, limiter.nanosUntilAvailable(1));
        }

        @Test
        void accountsForElapsedTimeInCurrentPeriod() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(40);
            assertEquals(60, limiter.nanosUntilAvailable(1));
        }

        @Test
        void returnsTimeForMultipleMissingPeriods() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));

            // Need 6 tokens, 2 per period -> 3 periods
            assertEquals(300, limiter.nanosUntilAvailable(6));
        }

        @Test
        void subtractsElapsedTimeFromMultiplePeriods() {
            TokenBucketRateLimiter limiter = newLimiter(10, 2, 100);
            assertTrue(limiter.tryAcquire(10));

            now.addAndGet(250); // elapsed in current period = 50
            // 3 periods * 100 - 50 = 250
            assertEquals(250, limiter.nanosUntilAvailable(6));
        }

        @Test
        void negativePermitsRejected() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(-1));
        }

        @Test
        void tooManyPermitsRejected() {
            TokenBucketRateLimiter limiter = newLimiter(10, 1, 100);
            assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(11));
        }
    }

    @Nested
    @DisplayName("Integration scenarios")
    class IntegrationScenarios {

        @Test
        void acquireConsumeRefillCycle() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 1_000);

            assertTrue(limiter.tryAcquire(5));
            assertFalse(limiter.tryAcquire(1));

            now.addAndGet(1_000);
            assertTrue(limiter.tryAcquire(1));
            assertEquals(0, limiter.availableTokens());

            now.addAndGet(3_000);
            assertEquals(3, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(3));
            assertFalse(limiter.tryAcquire(1));
        }

        @Test
        void staggeredRefillWithLeftoverTime() {
            TokenBucketRateLimiter limiter = newLimiter(3, 1, 100);

            assertTrue(limiter.tryAcquire(3));

            now.addAndGet(250); // 2 periods -> 2 tokens, leftover 50
            assertEquals(2, limiter.availableTokens());

            assertTrue(limiter.tryAcquire(2));
            assertEquals(0, limiter.availableTokens());

            now.addAndGet(50); // completes the previous period
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void customClockSupplierIsUsed() {
            AtomicLong custom = new AtomicLong(0);
            LongSupplier supplier = custom::get;
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(2, 1, 10, supplier);

            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(2));

            custom.set(10);
            assertEquals(1, limiter.availableTokens());

            custom.set(20);
            assertEquals(2, limiter.availableTokens());
        }
    }
}
