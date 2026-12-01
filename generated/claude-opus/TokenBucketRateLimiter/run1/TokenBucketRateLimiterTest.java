package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.LongSupplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TokenBucketRateLimiterTest {

    /** A manually controlled nanosecond clock. */
    private static final class FakeClock implements LongSupplier {
        private long now;
        private int calls;

        FakeClock(long start) {
            this.now = start;
        }

        void set(long nanos) {
            this.now = nanos;
        }

        void advance(long nanos) {
            this.now += nanos;
        }

        int calls() {
            return calls;
        }

        @Override
        public long getAsLong() {
            calls++;
            return now;
        }
    }

    private FakeClock clock;

    @BeforeEach
    void setUp() {
        clock = new FakeClock(0L);
    }

    // ------------------------------------------------------------------
    // Constructor
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Constructor")
    class ConstructorTests {

        @Test
        void validArgumentsCreateFullBucket() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);
            assertEquals(5, limiter.capacity());
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void minimalValidArguments() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1, 1, clock);
            assertEquals(1, limiter.capacity());
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void constructorReadsClockOnce() {
            new TokenBucketRateLimiter(3, 1, 10, clock);
            assertEquals(1, clock.calls());
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -100L, Long.MIN_VALUE})
        void invalidCapacityThrows(long capacity) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(capacity, 1, 1, clock));
            assertTrue(ex.getMessage().contains("capacity"));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -100L, Long.MIN_VALUE})
        void invalidRefillTokensThrows(long refillTokens) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(1, refillTokens, 1, clock));
            assertTrue(ex.getMessage().contains("refillTokens"));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -100L, Long.MIN_VALUE})
        void invalidRefillPeriodThrows(long period) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(1, 1, period, clock));
            assertTrue(ex.getMessage().contains("refillPeriodNanos"));
        }

        @Test
        void nullClockThrowsNullPointerException() {
            assertThrows(NullPointerException.class,
                    () -> new TokenBucketRateLimiter(1, 1, 1, null));
        }

        @Test
        void numericValidationHappensBeforeNullCheck() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(0, 1, 1, null));
        }

        @Test
        void largeValuesAreAccepted() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(
                    Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE, clock);
            assertEquals(Long.MAX_VALUE, limiter.capacity());
            assertEquals(Long.MAX_VALUE, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------
    // tryAcquire
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("tryAcquire")
    class TryAcquireTests {

        @Test
        void noArgAcquiresSingleToken() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
            assertTrue(limiter.tryAcquire());
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void noArgFailsWhenEmpty() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);
            assertTrue(limiter.tryAcquire());
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void acquireMultiplePermits() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1, 100, clock);
            assertTrue(limiter.tryAcquire(4));
            assertEquals(6, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(6));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void acquireExactlyCapacityWhenFull() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(7, 1, 100, clock);
            assertTrue(limiter.tryAcquire(7));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void allOrNothingWhenInsufficientTokens() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(3));
            assertFalse(limiter.tryAcquire(3));
            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(2));
            assertEquals(0, limiter.availableTokens());
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, Long.MIN_VALUE})
        void permitsBelowOneThrow(long permits) {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(permits));
            assertEquals(5, limiter.availableTokens());
        }

        @ParameterizedTest
        @ValueSource(longs = {6L, 100L, Long.MAX_VALUE})
        void permitsAboveCapacityThrow(long permits) {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> limiter.tryAcquire(permits));
            assertTrue(ex.getMessage().contains("permits"));
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void permitsAboveCapacityThrowEvenWhenEmpty() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1, 100, clock);
            assertTrue(limiter.tryAcquire());
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(2));
        }

        @Test
        void acquireSucceedsAfterRefill() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1, 100, clock);
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());
            clock.advance(100);
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());
        }
    }

    // ------------------------------------------------------------------
    // Refill behavior
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Refill")
    class RefillTests {

        @Test
        void noRefillBeforeFullPeriod() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(5));
            clock.set(99);
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void refillExactlyAtPeriodBoundary() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2, 100, clock);
            assertTrue(limiter.tryAcquire(5));
            clock.set(100);
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void multiplePeriodsAddMultipleBatches() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
            assertTrue(limiter.tryAcquire(10));
            clock.set(350);
            assertEquals(6, limiter.availableTokens());
            clock.set(400);
            assertEquals(8, limiter.availableTokens());
        }

        @Test
        void partialPeriodTimeIsCarriedOver() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1, 100, clock);
            assertTrue(limiter.tryAcquire(10));
            clock.advance(150);
            assertEquals(1, limiter.availableTokens());
            clock.advance(50);
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void refillNeverExceedsCapacity() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 3, 10, clock);
            assertTrue(limiter.tryAcquire(1));
            clock.advance(10);
            assertEquals(5, limiter.availableTokens());
            clock.advance(1_000);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void refillCappedWhenBatchWouldOvershoot() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
            assertTrue(limiter.tryAcquire(5));
            clock.set(200); // two batches = 6, but only 5 missing
            assertEquals(10, limiter.availableTokens());
        }

        @Test
        void fullBucketStillAdvancesReferenceTime() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
            clock.set(150);
            assertTrue(limiter.tryAcquire()); // refill at 150 moves reference to 100
            assertEquals(2, limiter.availableTokens());
            clock.set(199);
            assertEquals(2, limiter.availableTokens());
            clock.set(200);
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void referenceTimeStartsAtConstructionClockValue() {
            clock.set(1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);
            assertTrue(limiter.tryAcquire(2));
            clock.set(1_099);
            assertEquals(0, limiter.availableTokens());
            clock.set(1_100);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void negativeStartingClockWorks() {
            clock.set(-1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);
            assertTrue(limiter.tryAcquire(2));
            clock.set(-901);
            assertEquals(0, limiter.availableTokens());
            clock.set(-900);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void refillPeriodOfOneNanosecond() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 1, clock);
            assertTrue(limiter.tryAcquire(5));
            clock.advance(3);
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void clockMovingBackwardsAddsNoTokens() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
            assertTrue(limiter.tryAcquire(3));
            clock.set(-1_000);
            assertEquals(0, limiter.availableTokens());
            assertFalse(limiter.tryAcquire());
        }

        @Test
        void clockMovingBackwardsDoesNotChangeReferenceTime() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
            assertTrue(limiter.tryAcquire(3));
            clock.set(-1_000);
            assertEquals(0, limiter.availableTokens());
            clock.set(99);
            assertEquals(0, limiter.availableTokens());
            clock.set(100);
            assertEquals(1, limiter.availableTokens());
            clock.set(300);
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void saturatesInsteadOfOverflowingWithHugeRefillTokens() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(1_000, Long.MAX_VALUE, 1, clock);
            assertTrue(limiter.tryAcquire(1_000));
            clock.advance(10);
            assertEquals(1_000, limiter.availableTokens());
        }

        @Test
        void saturatesAfterVeryLongIdleTime() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 1, clock);
            assertTrue(limiter.tryAcquire(5));
            clock.set(Long.MAX_VALUE);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void saturatesWithMaxCapacity() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(Long.MAX_VALUE, Long.MAX_VALUE, 10, clock);
            assertTrue(limiter.tryAcquire(Long.MAX_VALUE));
            assertEquals(0, limiter.availableTokens());
            clock.advance(25);
            assertEquals(Long.MAX_VALUE, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------
    // availableTokens
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("availableTokens")
    class AvailableTokensTests {

        @Test
        void doesNotConsumeTokens() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(4, 1, 100, clock);
            assertEquals(4, limiter.availableTokens());
            assertEquals(4, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(4));
        }

        @Test
        void reflectsConsumption() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(4, 1, 100, clock);
            limiter.tryAcquire();
            assertEquals(3, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------
    // nanosUntilAvailable
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("nanosUntilAvailable")
    class NanosUntilAvailableTests {

        @Test
        void zeroWhenTokensAvailable() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertEquals(0, limiter.nanosUntilAvailable(1));
            assertEquals(0, limiter.nanosUntilAvailable(5));
        }

        @Test
        void zeroWhenExactlyEnoughTokens() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(3));
            assertEquals(0, limiter.nanosUntilAvailable(2));
        }

        @Test
        void singlePeriodNeeded() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1, 100, clock);
            assertTrue(limiter.tryAcquire());
            assertEquals(100, limiter.nanosUntilAvailable(1));
        }

        @Test
        void usesCeilingDivisionForPeriods() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
            assertTrue(limiter.tryAcquire(10));
            // missing 7, 3 per period -> 3 periods
            assertEquals(300, limiter.nanosUntilAvailable(7));
            // missing 6 -> exactly 2 periods
            assertEquals(200, limiter.nanosUntilAvailable(6));
            // missing 1 -> 1 period
            assertEquals(100, limiter.nanosUntilAvailable(1));
        }

        @Test
        void subtractsElapsedTimeInCurrentPeriod() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
            assertTrue(limiter.tryAcquire(10));
            clock.set(40);
            assertEquals(260, limiter.nanosUntilAvailable(7));
        }

        @Test
        void accountsForRefillThatAlreadyHappened() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
            assertTrue(limiter.tryAcquire(10));
            clock.set(100); // 3 tokens now, missing 4 -> 2 periods
            assertEquals(200, limiter.nanosUntilAvailable(7));
        }

        @Test
        void partialTokensAndPartialPeriod() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1, 100, clock);
            assertTrue(limiter.tryAcquire(8));
            clock.set(30);
            assertEquals(270, limiter.nanosUntilAvailable(5));
        }

        @Test
        void predictionIsAccurate() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
            assertTrue(limiter.tryAcquire(10));
            clock.set(40);
            long wait = limiter.nanosUntilAvailable(7);
            clock.advance(wait - 1);
            assertFalse(limiter.tryAcquire(7));
            clock.advance(1);
            assertTrue(limiter.tryAcquire(7));
        }

        @Test
        void doesNotConsumeTokens() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(2));
            limiter.nanosUntilAvailable(3);
            limiter.nanosUntilAvailable(5);
            assertEquals(3, limiter.availableTokens());
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, Long.MIN_VALUE})
        void permitsBelowOneThrow(long permits) {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertThrows(IllegalArgumentException.class,
                    () -> limiter.nanosUntilAvailable(permits));
        }

        @ParameterizedTest
        @ValueSource(longs = {6L, 1_000L, Long.MAX_VALUE})
        void permitsAboveCapacityThrow(long permits) {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertThrows(IllegalArgumentException.class,
                    () -> limiter.nanosUntilAvailable(permits));
        }
    }

    // ------------------------------------------------------------------
    // capacity
    // ------------------------------------------------------------------

    @Test
    void capacityIsConstantRegardlessOfUsage() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(8, 2, 50, clock);
        assertEquals(8, limiter.capacity());
        limiter.tryAcquire(8);
        assertEquals(8, limiter.capacity());
        clock.advance(500);
        assertEquals(8, limiter.capacity());
    }

    @Test
    void capacityDoesNotReadClock() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(8, 2, 50, clock);
        int before = clock.calls();
        limiter.capacity();
        assertEquals(before, clock.calls());
    }
}
