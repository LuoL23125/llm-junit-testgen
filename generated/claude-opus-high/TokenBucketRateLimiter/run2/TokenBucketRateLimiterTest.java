package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.LongSupplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

        void advance(long nanos) {
            now += nanos;
        }

        void set(long nanos) {
            now = nanos;
        }
    }

    // ------------------------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Construction")
    class Construction {

        @Test
        void bucketStartsFull() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertEquals(5, limiter.availableTokens());
            assertEquals(5, limiter.capacity());
        }

        @Test
        void minimalValidArgumentsAreAccepted() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1, 1, clock);
            assertEquals(1, limiter.capacity());
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void capacityReturnsConfiguredValue() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(42, 3, 1_000, new FakeClock(0));
            assertEquals(42, limiter.capacity());
        }

        @Test
        void capacityDoesNotChangeWhenTokensAreConsumed() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(3, 1, 100, new FakeClock(0));
            assertTrue(limiter.tryAcquire(3));
            assertEquals(3, limiter.capacity());
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void referenceTimeIsTakenFromClockAtConstruction() {
            FakeClock clock = new FakeClock(1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);
            assertTrue(limiter.tryAcquire(2));

            clock.set(1_099);
            assertEquals(0, limiter.availableTokens());

            clock.set(1_100);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void worksWithNegativeClockValues() {
            FakeClock clock = new FakeClock(-500);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
            assertTrue(limiter.tryAcquire(3));

            clock.set(-401);
            assertEquals(0, limiter.availableTokens());

            clock.set(-400);
            assertEquals(1, limiter.availableTokens());

            clock.set(-100);
            assertEquals(3, limiter.availableTokens());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -100, Long.MIN_VALUE})
        void invalidCapacityThrows(long capacity) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(capacity, 1, 100, new FakeClock(0)));
            assertTrue(ex.getMessage().contains("capacity"));
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -100, Long.MIN_VALUE})
        void invalidRefillTokensThrows(long refillTokens) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(5, refillTokens, 100, new FakeClock(0)));
            assertTrue(ex.getMessage().contains("refillTokens"));
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -100, Long.MIN_VALUE})
        void invalidRefillPeriodThrows(long refillPeriodNanos) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new TokenBucketRateLimiter(5, 1, refillPeriodNanos, new FakeClock(0)));
            assertTrue(ex.getMessage().contains("refillPeriodNanos"));
        }

        @Test
        void nullClockThrowsNullPointerException() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> new TokenBucketRateLimiter(5, 1, 100, null));
            assertEquals("clock", ex.getMessage());
        }

        @Test
        void largeValidArgumentsAreAccepted() {
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(
                    Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE, new FakeClock(0));
            assertEquals(Long.MAX_VALUE, limiter.capacity());
            assertEquals(Long.MAX_VALUE, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------------------------
    // tryAcquire
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("tryAcquire")
    class TryAcquire {

        @Test
        void noArgTryAcquireTakesOneTokenAtATime() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(3, 1, 100, new FakeClock(0));
            assertTrue(limiter.tryAcquire());
            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire());
            assertTrue(limiter.tryAcquire());
            assertEquals(0, limiter.availableTokens());
            assertFalse(limiter.tryAcquire());
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void tryAcquireWithPermitsTakesThatMany() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(10, 1, 100, new FakeClock(0));
            assertTrue(limiter.tryAcquire(4));
            assertEquals(6, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(6));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void acquiringFullCapacityFromFullBucketSucceeds() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(7, 1, 100, new FakeClock(0));
            assertTrue(limiter.tryAcquire(7));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void tryAcquireIsAllOrNothing() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(5, 1, 100, new FakeClock(0));
            assertTrue(limiter.tryAcquire(3));
            assertFalse(limiter.tryAcquire(3));
            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(2));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void repeatedFailuresDoNotChangeState() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);
            assertTrue(limiter.tryAcquire(2));
            for (int i = 0; i < 10; i++) {
                assertFalse(limiter.tryAcquire());
            }
            assertEquals(0, limiter.availableTokens());
            clock.advance(100);
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, 6, 100, Long.MAX_VALUE, Long.MIN_VALUE})
        void invalidPermitsThrow(long permits) {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(5, 1, 100, new FakeClock(0));
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(permits));
        }

        @Test
        void invalidPermitsMessageDescribesRange() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(5, 1, 100, new FakeClock(0));
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> limiter.tryAcquire(0));
            assertEquals("permits must be between 1 and 5: 0", ex.getMessage());
        }

        @Test
        void invalidPermitsDoNotConsumeTokens() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(5, 1, 100, new FakeClock(0));
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(6));
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(0));
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void permitsGreaterThanCapacityThrowEvenWhenEmpty() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(1, 1, 100, new FakeClock(0));
            assertTrue(limiter.tryAcquire());
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(2));
        }

        @Test
        void tryAcquireRefillsLazily() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
            assertTrue(limiter.tryAcquire(3));
            assertFalse(limiter.tryAcquire());
            clock.advance(100);
            // No availableTokens() call in between: tryAcquire itself must refill.
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());
        }
    }

    // ------------------------------------------------------------------------------------
    // Refill
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Refill")
    class Refill {

        @Test
        void noTokensAddedBeforeAFullPeriod() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(5));

            clock.set(1);
            assertEquals(0, limiter.availableTokens());
            clock.set(99);
            assertEquals(0, limiter.availableTokens());
            clock.set(100);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void multiplePeriodsAddMultipleBatches() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
            assertTrue(limiter.tryAcquire(10));

            clock.set(300);
            assertEquals(6, limiter.availableTokens());
        }

        @Test
        void refillNeverExceedsCapacity() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(2));

            clock.set(10_000);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void batchLargerThanMissingTokensIsCappedAtCapacity() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 3, 10, clock);
            assertTrue(limiter.tryAcquire(1));

            clock.set(10);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void fullBucketStaysFullAsTimePasses() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(4, 2, 100, clock);
            clock.set(1_000);
            assertEquals(4, limiter.availableTokens());
            clock.set(5_000);
            assertEquals(4, limiter.availableTokens());
        }

        @Test
        void leftoverPartialPeriodIsKept() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(5));

            clock.advance(150);
            assertEquals(1, limiter.availableTokens());

            clock.advance(49);
            assertEquals(1, limiter.availableTokens());

            clock.advance(1);
            assertEquals(2, limiter.availableTokens());
        }

        @Test
        void leftoverPartialPeriodIsKeptWhileBucketIsFull() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);

            clock.set(250);
            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(2));

            clock.set(299);
            assertEquals(0, limiter.availableTokens());

            clock.set(300);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void smallAdvancesAccumulateAcrossCalls() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
            assertTrue(limiter.tryAcquire(3));

            clock.advance(30);
            assertEquals(0, limiter.availableTokens());
            clock.advance(30);
            assertEquals(0, limiter.availableTokens());
            clock.advance(30);
            assertEquals(0, limiter.availableTokens());
            clock.advance(30);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void periodOfOneNanosecondRefillsEveryTick() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 1, clock);
            assertTrue(limiter.tryAcquire(3));
            clock.advance(1);
            assertEquals(1, limiter.availableTokens());
            clock.advance(1);
            assertEquals(2, limiter.availableTokens());
            clock.advance(5);
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void interleavedAcquireAndRefill() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 10, clock);
            assertTrue(limiter.tryAcquire(3));

            clock.set(10);
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());

            clock.set(25);
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());

            clock.set(30);
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());
        }

        @Test
        void clockMovingBackwardsAddsNoTokens() {
            FakeClock clock = new FakeClock(1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(5));

            clock.set(900);
            assertEquals(0, limiter.availableTokens());
            assertFalse(limiter.tryAcquire());

            clock.set(-1_000_000);
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        void refillResumesAfterClockPassesReferenceTimeAgain() {
            FakeClock clock = new FakeClock(1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(5));

            clock.set(500);
            assertEquals(0, limiter.availableTokens());

            // Reference time must still be 1_000, not 500.
            clock.set(1_099);
            assertEquals(0, limiter.availableTokens());

            clock.set(1_100);
            assertEquals(1, limiter.availableTokens());

            clock.set(1_300);
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void clockMovingBackwardsKeepsFullBucketFull() {
            FakeClock clock = new FakeClock(1_000);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            clock.set(0);
            assertEquals(5, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(5));
            assertFalse(limiter.tryAcquire());
        }

        @Test
        void hugeRefillBatchDoesNotOverflow() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(3, Long.MAX_VALUE, 1, clock);
            assertTrue(limiter.tryAcquire(1));

            clock.advance(1);
            assertEquals(3, limiter.availableTokens());

            assertTrue(limiter.tryAcquire(3));
            clock.advance(1_000_000);
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        void veryLongElapsedTimeDoesNotOverflow() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 7, 1, clock);
            assertTrue(limiter.tryAcquire(5));

            clock.set(Long.MAX_VALUE / 2);
            assertEquals(5, limiter.availableTokens());

            assertTrue(limiter.tryAcquire(5));
            clock.advance(1);
            assertEquals(5, limiter.availableTokens());
        }

        @Test
        void referenceTimeAdvancesCorrectlyAfterLongElapsedTime() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 1, clock);
            assertTrue(limiter.tryAcquire(5));

            clock.set(Long.MAX_VALUE / 2);
            assertEquals(5, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(5));

            clock.advance(1);
            assertEquals(1, limiter.availableTokens());
        }

        @Test
        void maximumCapacityRefillsWithoutOverflow() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(Long.MAX_VALUE, 2, 1, clock);
            assertTrue(limiter.tryAcquire(1));
            assertEquals(Long.MAX_VALUE - 1, limiter.availableTokens());

            clock.advance(10);
            assertEquals(Long.MAX_VALUE, limiter.availableTokens());

            assertTrue(limiter.tryAcquire(Long.MAX_VALUE));
            assertEquals(0, limiter.availableTokens());

            clock.advance(5);
            assertEquals(10, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------------------------
    // nanosUntilAvailable
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("nanosUntilAvailable")
    class NanosUntilAvailable {

        @Test
        void zeroWhenTokensAreAvailable() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(5, 1, 100, new FakeClock(0));
            assertEquals(0, limiter.nanosUntilAvailable(1));
            assertEquals(0, limiter.nanosUntilAvailable(5));
        }

        @Test
        void zeroWhenExactlyEnoughTokensRemain() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(5, 1, 100, new FakeClock(0));
            assertTrue(limiter.tryAcquire(3));
            assertEquals(0, limiter.nanosUntilAvailable(2));
        }

        @Test
        void fullPeriodsWhenJustEmptied() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(5, 1, 100, new FakeClock(0));
            assertTrue(limiter.tryAcquire(5));
            assertEquals(100, limiter.nanosUntilAvailable(1));
            assertEquals(300, limiter.nanosUntilAvailable(3));
            assertEquals(500, limiter.nanosUntilAvailable(5));
        }

        @Test
        void accountsForElapsedTimeInCurrentPeriod() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
            assertTrue(limiter.tryAcquire(10));

            clock.set(30);
            assertEquals(270, limiter.nanosUntilAvailable(5));
        }

        @Test
        void usesCeilingDivisionForPeriodsNeeded() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(10, 2, 100, new FakeClock(0));
            assertTrue(limiter.tryAcquire(10));
            assertEquals(100, limiter.nanosUntilAvailable(1));
            assertEquals(100, limiter.nanosUntilAvailable(2));
            assertEquals(200, limiter.nanosUntilAvailable(3));
        }

        @Test
        void accountsForLeftoverPartialPeriod() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(5));

            clock.set(150);
            assertEquals(1, limiter.availableTokens());
            assertEquals(50, limiter.nanosUntilAvailable(2));
        }

        @Test
        void refillsBeforeComputing() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(5));

            clock.set(300);
            assertEquals(0, limiter.nanosUntilAvailable(3));
            assertEquals(100, limiter.nanosUntilAvailable(4));
        }

        @Test
        void doesNotConsumeTokens() {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
            assertTrue(limiter.tryAcquire(3));

            assertEquals(0, limiter.nanosUntilAvailable(2));
            assertEquals(100, limiter.nanosUntilAvailable(3));
            assertEquals(2, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(2));
        }

        @ParameterizedTest(name = "cap={0}, refill={1}, period={2}, wait={3}, permits={4} -> {5}")
        @CsvSource({
                "5, 1, 100, 0, 1, 100",
                "5, 1, 100, 40, 3, 260",
                "10, 3, 50, 10, 10, 190",
                "10, 4, 7, 6, 9, 15",
                "1, 1, 1000, 999, 1, 1"
        })
        void predictionMatchesActualAvailability(long capacity, long refillTokens, long period,
                                                 long waitAfterDrain, long permits,
                                                 long expectedNanos) {
            FakeClock clock = new FakeClock(0);
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(capacity, refillTokens, period, clock);
            assertTrue(limiter.tryAcquire(capacity));
            clock.advance(waitAfterDrain);

            long nanos = limiter.nanosUntilAvailable(permits);
            assertEquals(expectedNanos, nanos);

            clock.advance(nanos - 1);
            assertFalse(limiter.tryAcquire(permits));

            clock.advance(1);
            assertTrue(limiter.tryAcquire(permits));
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, 6, Long.MAX_VALUE, Long.MIN_VALUE})
        void invalidPermitsThrow(long permits) {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(5, 1, 100, new FakeClock(0));
            assertThrows(IllegalArgumentException.class,
                    () -> limiter.nanosUntilAvailable(permits));
        }

        @Test
        void invalidPermitsMessageDescribesRange() {
            TokenBucketRateLimiter limiter =
                    new TokenBucketRateLimiter(5, 1, 100, new FakeClock(0));
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> limiter.nanosUntilAvailable(6));
            assertEquals("permits must be between 1 and 5: 6", ex.getMessage());
        }
    }
}
