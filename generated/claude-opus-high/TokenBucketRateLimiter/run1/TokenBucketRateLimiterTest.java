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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TokenBucketRateLimiterTest {

    private static final long CAPACITY = 10;
    private static final long REFILL_TOKENS = 2;
    private static final long PERIOD = 100;

    /** Manually controlled nanosecond clock. */
    static final class FakeClock implements LongSupplier {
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

    private FakeClock clock;

    @BeforeEach
    void setUp() {
        clock = new FakeClock(0);
    }

    private TokenBucketRateLimiter newLimiter(long capacity, long refillTokens, long period) {
        return new TokenBucketRateLimiter(capacity, refillTokens, period, clock);
    }

    private TokenBucketRateLimiter defaultLimiter() {
        return newLimiter(CAPACITY, REFILL_TOKENS, PERIOD);
    }

    private static void drain(TokenBucketRateLimiter limiter) {
        assertTrue(limiter.tryAcquire(limiter.capacity()));
        assertEquals(0, limiter.availableTokens());
    }

    // ------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Construction")
    class Construction {

        @Test
        @DisplayName("bucket starts full and reports its capacity")
        void startsFull() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            assertEquals(CAPACITY, limiter.capacity());
            assertEquals(CAPACITY, limiter.availableTokens());
        }

        @Test
        @DisplayName("minimal valid arguments (1, 1, 1) work")
        void minimalValidArguments() {
            TokenBucketRateLimiter limiter = newLimiter(1, 1, 1);
            assertEquals(1, limiter.capacity());
            assertEquals(1, limiter.availableTokens());
            assertTrue(limiter.tryAcquire());
            assertFalse(limiter.tryAcquire());
            clock.advance(1);
            assertTrue(limiter.tryAcquire());
        }

        @Test
        @DisplayName("very large arguments are accepted")
        void largeArgumentsAccepted() {
            TokenBucketRateLimiter limiter = newLimiter(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE);
            assertEquals(Long.MAX_VALUE, limiter.capacity());
            assertEquals(Long.MAX_VALUE, limiter.availableTokens());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -100, Long.MIN_VALUE})
        @DisplayName("non-positive capacity is rejected")
        void rejectsNonPositiveCapacity(long capacity) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> newLimiter(capacity, 1, 1));
            assertTrue(ex.getMessage().contains("capacity"));
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -100, Long.MIN_VALUE})
        @DisplayName("non-positive refillTokens is rejected")
        void rejectsNonPositiveRefillTokens(long refillTokens) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> newLimiter(5, refillTokens, 1));
            assertTrue(ex.getMessage().contains("refillTokens"));
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -100, Long.MIN_VALUE})
        @DisplayName("non-positive refillPeriodNanos is rejected")
        void rejectsNonPositiveRefillPeriod(long period) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> newLimiter(5, 1, period));
            assertTrue(ex.getMessage().contains("refillPeriodNanos"));
        }

        @Test
        @DisplayName("null clock is rejected")
        void rejectsNullClock() {
            assertThrows(NullPointerException.class,
                    () -> new TokenBucketRateLimiter(5, 1, 1, null));
        }

        @Test
        @DisplayName("clock reading at construction is the refill reference time")
        void usesConstructionTimeAsReference() {
            clock.set(1_000_000L);
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(PERIOD - 1);
            assertEquals(0, limiter.availableTokens());
            clock.advance(1);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("negative clock readings work as a reference time")
        void negativeStartTime() {
            clock.set(-1_000L);
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.set(-901L);
            assertEquals(0, limiter.availableTokens());
            clock.set(-900L);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------
    // tryAcquire
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("tryAcquire")
    class TryAcquire {

        @Test
        @DisplayName("tryAcquire() takes one token at a time until empty")
        void singlePermitConsumesOneToken() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            for (long i = 1; i <= CAPACITY; i++) {
                assertTrue(limiter.tryAcquire());
                assertEquals(CAPACITY - i, limiter.availableTokens());
            }
            assertFalse(limiter.tryAcquire());
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        @DisplayName("tryAcquire(n) takes n tokens")
        void multiplePermits() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            assertTrue(limiter.tryAcquire(3));
            assertEquals(7, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(7));
            assertEquals(0, limiter.availableTokens());
            assertFalse(limiter.tryAcquire(1));
        }

        @Test
        @DisplayName("acquiring exactly the capacity succeeds")
        void acquireWholeCapacity() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            assertTrue(limiter.tryAcquire(CAPACITY));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        @DisplayName("is all-or-nothing: insufficient tokens consumes nothing")
        void allOrNothing() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            assertTrue(limiter.tryAcquire(7));
            assertEquals(3, limiter.availableTokens());
            assertFalse(limiter.tryAcquire(4));
            assertEquals(3, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(3));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        @DisplayName("repeated failures do not affect later refills")
        void failuresDoNotAffectRefill() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            for (int i = 0; i < 5; i++) {
                assertFalse(limiter.tryAcquire());
            }
            clock.advance(PERIOD);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("refills lazily at the start of tryAcquire")
        void refillsLazily() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(PERIOD);
            assertTrue(limiter.tryAcquire(REFILL_TOKENS));
            assertFalse(limiter.tryAcquire(1));
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, Long.MIN_VALUE, CAPACITY + 1, Long.MAX_VALUE})
        @DisplayName("out-of-range permits are rejected and consume nothing")
        void rejectsInvalidPermits(long permits) {
            TokenBucketRateLimiter limiter = defaultLimiter();
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> limiter.tryAcquire(permits));
            assertTrue(ex.getMessage().contains("permits"));
            assertEquals(CAPACITY, limiter.availableTokens());
        }

        @Test
        @DisplayName("permits greater than capacity are rejected even on an empty bucket")
        void rejectsPermitsAboveCapacityWhenEmpty() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(CAPACITY + 1));
            assertEquals(0, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------
    // Refill
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Refill")
    class Refill {

        @Test
        @DisplayName("no tokens added before a full period has elapsed")
        void noRefillBeforeFullPeriod() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(PERIOD - 1);
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        @DisplayName("exactly one period adds one batch")
        void exactlyOnePeriod() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(PERIOD);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("several periods add several batches")
        void multiplePeriods() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(3 * PERIOD);
            assertEquals(3 * REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("only full periods count")
        void onlyFullPeriodsCount() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(3 * PERIOD + PERIOD - 1);
            assertEquals(3 * REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("never exceeds capacity")
        void neverExceedsCapacity() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            assertTrue(limiter.tryAcquire(1));
            clock.advance(PERIOD);
            assertEquals(CAPACITY, limiter.availableTokens());
            clock.advance(50 * PERIOD);
            assertEquals(CAPACITY, limiter.availableTokens());
        }

        @Test
        @DisplayName("a batch that would overflow is clamped to capacity")
        void partialBatchClamped() {
            TokenBucketRateLimiter limiter = newLimiter(10, 5, PERIOD);
            assertTrue(limiter.tryAcquire(1));
            clock.advance(PERIOD);
            assertEquals(10, limiter.availableTokens());
        }

        @Test
        @DisplayName("refillTokens larger than capacity just fills the bucket")
        void refillLargerThanCapacity() {
            TokenBucketRateLimiter limiter = newLimiter(3, 10, PERIOD);
            drain(limiter);
            clock.advance(PERIOD);
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        @DisplayName("leftover time from a partial period is kept (150 ns then 50 ns)")
        void leftoverTimeIsKept() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(150);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
            clock.advance(49);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
            clock.advance(1);
            assertEquals(2 * REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("leftover time is kept across consumption")
        void leftoverKeptAcrossConsumption() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(150);
            assertTrue(limiter.tryAcquire(REFILL_TOKENS));
            assertEquals(0, limiter.availableTokens());
            clock.advance(50);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("frequent polling yields the same tokens as a single late check")
        void incrementalEqualsBulk() {
            TokenBucketRateLimiter polled = newLimiter(100, 2, 100);
            TokenBucketRateLimiter unpolled = newLimiter(100, 2, 100);
            drain(polled);
            drain(unpolled);
            for (int i = 0; i < 20; i++) {
                clock.advance(37);
                polled.availableTokens();
            }
            // 740 ns elapsed => 7 full periods => 14 tokens
            assertEquals(14, polled.availableTokens());
            assertEquals(14, unpolled.availableTokens());
        }

        @Test
        @DisplayName("time spent with a full bucket is not banked as extra tokens")
        void fullBucketDoesNotBankTokens() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            clock.advance(10 * PERIOD);
            assertTrue(limiter.tryAcquire(CAPACITY));
            assertEquals(0, limiter.availableTokens());
            clock.advance(PERIOD - 1);
            assertEquals(0, limiter.availableTokens());
            clock.advance(1);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("clock moving backwards adds no tokens and removes none")
        void clockBackwardsAddsNothing() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            assertTrue(limiter.tryAcquire(4));
            clock.set(-1_000);
            assertEquals(CAPACITY - 4, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(6));
            assertFalse(limiter.tryAcquire());
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        @DisplayName("refill resumes once the clock passes the reference time again")
        void refillResumesAfterBackwardsClock() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.set(-1_000);
            assertEquals(0, limiter.availableTokens());
            clock.set(PERIOD - 1);
            assertEquals(0, limiter.availableTokens());
            clock.set(PERIOD);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("backwards clock does not change the reference time")
        void backwardsClockKeepsReference() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.set(150); // one batch, reference becomes 100
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
            clock.set(50);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
            clock.set(199);
            assertEquals(REFILL_TOKENS, limiter.availableTokens());
            clock.set(200);
            assertEquals(2 * REFILL_TOKENS, limiter.availableTokens());
        }

        @Test
        @DisplayName("very long elapsed time saturates to capacity without overflow")
        void longElapsedSaturates() {
            TokenBucketRateLimiter limiter = newLimiter(5, 1, 1);
            drain(limiter);
            clock.set(Long.MAX_VALUE);
            assertEquals(5, limiter.availableTokens());
            assertTrue(limiter.tryAcquire(5));
            assertEquals(0, limiter.availableTokens());
        }

        @Test
        @DisplayName("huge refillTokens does not overflow")
        void hugeRefillTokens() {
            TokenBucketRateLimiter limiter = newLimiter(Long.MAX_VALUE, Long.MAX_VALUE, 1);
            assertTrue(limiter.tryAcquire(Long.MAX_VALUE));
            assertEquals(0, limiter.availableTokens());
            clock.advance(1);
            assertEquals(Long.MAX_VALUE, limiter.availableTokens());
        }

        @Test
        @DisplayName("huge capacity with many elapsed periods saturates without overflow")
        void hugeCapacityManyPeriods() {
            TokenBucketRateLimiter limiter = newLimiter(Long.MAX_VALUE, 3, 1);
            assertTrue(limiter.tryAcquire(10));
            assertEquals(Long.MAX_VALUE - 10, limiter.availableTokens());
            clock.set(Long.MAX_VALUE);
            assertEquals(Long.MAX_VALUE, limiter.availableTokens());
        }

        @Test
        @DisplayName("many elapsed periods fill the bucket")
        void manyPeriodsFillBucket() {
            TokenBucketRateLimiter limiter = newLimiter(1_000_000, 7, 3);
            drain(limiter);
            clock.set(3_000_000_000L);
            assertEquals(1_000_000, limiter.availableTokens());
        }
    }

    // ------------------------------------------------------------------
    // nanosUntilAvailable
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("nanosUntilAvailable")
    class NanosUntilAvailable {

        @Test
        @DisplayName("returns 0 when tokens are available and consumes nothing")
        void zeroWhenAvailable() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            assertEquals(0, limiter.nanosUntilAvailable(1));
            assertEquals(0, limiter.nanosUntilAvailable(CAPACITY));
            assertEquals(CAPACITY, limiter.availableTokens());
        }

        @Test
        @DisplayName("computes whole periods when empty at a period boundary")
        void emptyAtBoundary() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            assertEquals(100, limiter.nanosUntilAvailable(1));
            assertEquals(100, limiter.nanosUntilAvailable(2));
            assertEquals(200, limiter.nanosUntilAvailable(3));
            assertEquals(500, limiter.nanosUntilAvailable(10));
        }

        @Test
        @DisplayName("subtracts time already elapsed in the current period")
        void accountsForElapsedTime() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(30);
            assertEquals(70, limiter.nanosUntilAvailable(1));
            assertEquals(170, limiter.nanosUntilAvailable(3));
            assertEquals(470, limiter.nanosUntilAvailable(10));
        }

        @Test
        @DisplayName("refills before computing")
        void refillsFirst() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.advance(250); // 2 periods => 4 tokens, 50 ns into the next period
            assertEquals(0, limiter.nanosUntilAvailable(4));
            assertEquals(50, limiter.nanosUntilAvailable(5));
            assertEquals(150, limiter.nanosUntilAvailable(7));
            assertEquals(4, limiter.availableTokens());
        }

        @Test
        @DisplayName("uses ceiling division for partial batches")
        void ceilingDivision() {
            TokenBucketRateLimiter limiter = newLimiter(10, 3, 100);
            drain(limiter);
            assertEquals(100, limiter.nanosUntilAvailable(1));
            assertEquals(100, limiter.nanosUntilAvailable(3));
            assertEquals(200, limiter.nanosUntilAvailable(4));
            assertEquals(400, limiter.nanosUntilAvailable(10));
        }

        @Test
        @DisplayName("works with capacity 1")
        void capacityOne() {
            TokenBucketRateLimiter limiter = newLimiter(1, 1, 1_000);
            drain(limiter);
            assertEquals(1_000, limiter.nanosUntilAvailable(1));
            clock.advance(400);
            assertEquals(600, limiter.nanosUntilAvailable(1));
        }

        @Test
        @DisplayName("does not consume tokens when called repeatedly")
        void doesNotConsume() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            assertTrue(limiter.tryAcquire(7));
            for (int i = 0; i < 5; i++) {
                assertEquals(100, limiter.nanosUntilAvailable(4));
            }
            assertEquals(3, limiter.availableTokens());
        }

        @Test
        @DisplayName("returns 0 for available tokens even if clock moved backwards")
        void zeroWhenAvailableAfterBackwardsClock() {
            TokenBucketRateLimiter limiter = defaultLimiter();
            clock.set(-500);
            assertEquals(0, limiter.nanosUntilAvailable(CAPACITY));
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, Long.MIN_VALUE, CAPACITY + 1, Long.MAX_VALUE})
        @DisplayName("out-of-range permits are rejected")
        void rejectsInvalidPermits(long permits) {
            TokenBucketRateLimiter limiter = defaultLimiter();
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> limiter.nanosUntilAvailable(permits));
            assertTrue(ex.getMessage().contains("permits"));
            assertEquals(CAPACITY, limiter.availableTokens());
        }

        @ParameterizedTest(name = "permits={0}, offset={1}")
        @CsvSource({
                "1, 0",
                "1, 30",
                "3, 30",
                "10, 99",
                "5, 150",
                "10, 250",
                "7, 1",
                "2, 199"
        })
        @DisplayName("waiting exactly the returned time makes the permits available, one less does not")
        void returnedWaitIsExact(long permits, long offset) {
            TokenBucketRateLimiter limiter = defaultLimiter();
            drain(limiter);
            clock.set(offset);
            long wait = limiter.nanosUntilAvailable(permits);
            if (wait > 0) {
                clock.advance(wait - 1);
                assertFalse(limiter.tryAcquire(permits));
                clock.advance(1);
            }
            assertTrue(limiter.tryAcquire(permits));
        }
    }

    // ------------------------------------------------------------------
    // capacity
    // ------------------------------------------------------------------

    @Test
    @DisplayName("capacity() is unaffected by consumption and refill")
    void capacityIsConstant() {
        TokenBucketRateLimiter limiter = defaultLimiter();
        drain(limiter);
        assertEquals(CAPACITY, limiter.capacity());
        clock.advance(10 * PERIOD);
        limiter.availableTokens();
        assertEquals(CAPACITY, limiter.capacity());
    }
}
