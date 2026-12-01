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

    /** Manually controlled nanosecond clock. */
    private static final class FakeClock implements LongSupplier {
        private long now;

        FakeClock(long start) {
            this.now = start;
        }

        @Override
        public long getAsLong() {
            return now;
        }

        void set(long value) {
            now = value;
        }

        void advance(long delta) {
            now += delta;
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
    @DisplayName("Constructor validation")
    class ConstructorTests {

        @Test
        void validArgumentsCreateFullBucket() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertEquals(5, limiter.capacity());
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void minimalValidArguments() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1, 1, clock);
            assertEquals(1, limiter.capacity());
            assertEquals(1, limiter.availableTokens());
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -100L, Long.MIN_VALUE})
        void invalidCapacityThrows(long capacity) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(capacity, 1, 100, clock));
            assertTrue(ex.getMessage().contains("capacity"));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -100L, Long.MIN_VALUE})
        void invalidRefillTokensThrows(long refillTokens) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(5, refillTokens, 100, clock));
            assertTrue(ex.getMessage().contains("refillTokens"));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -100L, Long.MIN_VALUE})
        void invalidRefillPeriodThrows(long period) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(5, 1, period, clock));
            assertTrue(ex.getMessage().contains("refillPeriodNanos"));
        }

        @Test
        void nullClockThrowsNullPointerException() {
            assertThrows(NullPointerException.class,
                    () -> new TokenBucketRateLimiter(5, 1, 100, null));
        }

        @Test
        void numericValidationHappensBeforeNullCheck() {
            assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(0, 1, 100, null));
        }
    }

    // ------------------------------------------------------------------
    // tryAcquire
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("tryAcquire")
    class TryAcquireTests {

        @Test
        void noArgAcquireTakesOneToken() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
            assertTrue(limiter.tryAcquire());
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void noArgAcquireFailsWhenEmpty() {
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
        void acquireEntireCapacityAtOnce() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(7, 1, 100, clock);
            assertTrue(limiter.tryAcquire(7));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void acquireIsAllOrNothing() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(3));
            assertFalse(limiter.tryAcquire(3));
            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(2));
            assertEquals(0, limiter.availableTokens());
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, Long.MIN_VALUE})
        void permitsBelowOneThrows(long permits) {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(permits));
            assertEquals(5, limiter.availableTokens());
        }

        @ParameterizedTest
        @ValueSource(longs = {6L, 100L, Long.MAX_VALUE})
        void permitsAboveCapacityThrows(long permits) {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> limiter.tryAcquire(permits));
            assertTrue(ex.getMessage().contains("permits"));
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void acquireSucceedsAfterRefill() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);
            assertTrue(limiter.tryAcquire(2));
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
            limiter.tryAcquire(5);
            clock.advance(99);
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void refillExactlyAtPeriodBoundary() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            limiter.tryAcquire(5);
            clock.advance(100);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void multiplePeriodsAddMultipleBatches() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
            limiter.tryAcquire(10);
            clock.advance(300);
            assertEquals(6, limiter.availableTokens());
        }

        @Test
        void partialPeriodRemainderIsKept() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            limiter.tryAcquire(5);
            clock.advance(150);
            assertEquals(1, limiter.availableTokens());
            clock.advance(50);
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void remainderKeptAcrossManySmallSteps() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            limiter.tryAcquire(5);
            for (int i = 0; i < 9; i++) {
                clock.advance(10);
                assertEquals(0, limiter.availableTokens());
            }
            clock.advance(10);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void refillNeverExceedsCapacity() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 2, 100, clock);
            limiter.tryAcquire(1);
            clock.advance(100);
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void fullBucketStaysFullAsTimePasses() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(4, 1, 100, clock);
            clock.advance(1_000);
            assertEquals(4, limiter.availableTokens());
        }

        @Test
        void timeWhileFullIsNotBanked() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);
            clock.advance(250); // full the whole time; reference moves to 200
            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(2));
            assertEquals(0, limiter.availableTokens());
            clock.set(299);
            assertEquals(0, limiter.availableTokens());
            clock.set(300);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void largeTimeJumpRefillsToCapacity() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 1, clock);
            limiter.tryAcquire(5);
            clock.set(Long.MAX_VALUE);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void saturatesInsteadOfOverflowingWithHugeRefillAmounts() {
            long refill = Long.MAX_VALUE / 2;
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(Long.MAX_VALUE, refill, 1, clock);
            assertTrue(limiter.tryAcquire(Long.MAX_VALUE));
            assertEquals(0, limiter.availableTokens());
            clock.advance(10);
            assertEquals(Long.MAX_VALUE, limiter.availableTokens());
        }

        @Test
        void refillJustBelowSaturationThreshold() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
            limiter.tryAcquire(10);
            clock.advance(300); // 3 periods * 3 = 9
            assertEquals(9, limiter.availableTokens());
        }

        @Test
        void refillJustAboveSaturationThreshold() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
            limiter.tryAcquire(10);
            clock.advance(400); // 4 periods * 3 = 12, capped at 10
            assertEquals(10, limiter.availableTokens());
        }

        @Test
        void worksWithNegativeClockValues() {
            FakeClock negative = new FakeClock(-1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, negative);
            limiter.tryAcquire(3);
            negative.set(-900);
            assertEquals(1, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------
    // Clock moving backwards
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Clock moving backwards")
    class BackwardsClockTests {

        @Test
        void backwardsClockAddsNoTokens() {
            clock.set(1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            limiter.tryAcquire(5);
            clock.set(500);
            assertEquals(0, limiter.availableTokens());
            assertFalse(limiter.tryAcquire());
        }

        @Test
        void referenceTimeUnchangedAfterBackwardsClock() {
            clock.set(1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            limiter.tryAcquire(5);
            clock.set(500);
            assertEquals(0, limiter.availableTokens());
            clock.set(1_099);
            assertEquals(0, limiter.availableTokens());
            clock.set(1_100);
            assertEquals(1, limiter.availableTokens());
            clock.set(1_300);
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void backwardsClockDoesNotRemoveTokens() {
            clock.set(1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            limiter.tryAcquire(2);
            clock.set(0);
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
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
            assertEquals(0, limiter.nanosUntilAvailable(1));
            assertEquals(0, limiter.nanosUntilAvailable(10));
        }

        @Test
        void oneFullPeriodWhenEmptyAtPeriodStart() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
            limiter.tryAcquire(10);
            assertEquals(100, limiter.nanosUntilAvailable(1));
            assertEquals(100, limiter.nanosUntilAvailable(2));
        }

        @Test
        void accountsForElapsedTimeInCurrentPeriod() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
            limiter.tryAcquire(10);
            clock.advance(30);
            assertEquals(70, limiter.nanosUntilAvailable(1));
            assertEquals(170, limiter.nanosUntilAvailable(3));
            assertEquals(470, limiter.nanosUntilAvailable(10));
        }

        @Test
        void accountsForTokensAlreadyPresent() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
            limiter.tryAcquire(7); // 3 left
            assertEquals(0, limiter.nanosUntilAvailable(3));
            assertEquals(100, limiter.nanosUntilAvailable(4));
            assertEquals(100, limiter.nanosUntilAvailable(5));
            assertEquals(200, limiter.nanosUntilAvailable(6));
        }

        @Test
        void predictionIsAccurate() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
            limiter.tryAcquire(10);
            clock.advance(30);
            long wait = limiter.nanosUntilAvailable(3);
            clock.advance(wait - 1);
            assertFalse(limiter.tryAcquire(3));
            clock.advance(1);
            assertTrue(limiter.tryAcquire(3));
        }

        @Test
        void doesNotConsumeTokens() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            limiter.tryAcquire(2);
            assertEquals(0, limiter.nanosUntilAvailable(3));
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void appliesRefillBeforeComputing() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            limiter.tryAcquire(5);
            clock.advance(250); // 2 tokens, 50 ns into current period
            assertEquals(0, limiter.nanosUntilAvailable(2));
            assertEquals(50, limiter.nanosUntilAvailable(3));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, Long.MIN_VALUE})
        void permitsBelowOneThrows(long permits) {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(permits));
        }

        @ParameterizedTest
        @ValueSource(longs = {6L, 1_000L, Long.MAX_VALUE})
        void permitsAboveCapacityThrows(long permits) {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(permits));
        }
    }

    // ------------------------------------------------------------------
    // capacity / availableTokens
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("capacity and availableTokens")
    class AccessorTests {

        @Test
        void capacityIsConstant() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(8, 1, 100, clock);
            limiter.tryAcquire(5);
            clock.advance(1_000);
            assertEquals(8, limiter.capacity());
        }

        @Test
        void availableTokensIsIdempotentWithoutTimePassing() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            limiter.tryAcquire(2);
            assertEquals(3, limiter.availableTokens());
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void bucketStartsFullEvenWithLargeStartTime() {
            FakeClock late = new FakeClock(Long.MAX_VALUE - 10);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(4, 1, 100, late);
            assertEquals(4, limiter.availableTokens());
        }
    }
}
