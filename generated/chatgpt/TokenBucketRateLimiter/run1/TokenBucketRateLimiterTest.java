package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class TokenBucketRateLimiterTest {

    private AtomicLong clock;
    private TokenBucketRateLimiter limiter;

    @BeforeEach
    void setUp() {
        clock = new AtomicLong(0L);
        limiter = new TokenBucketRateLimiter(5, 2, 100, clock::get);
    }

    @Test
    void constructorStartsWithFullBucket() {
        assertEquals(5L, limiter.capacity());
        assertEquals(5L, limiter.availableTokens());
    }

    @Test
    void constructorAcceptsMinimumValidValues() {
        TokenBucketRateLimiter minimum =
                new TokenBucketRateLimiter(1, 1, 1, () -> 0L);

        assertEquals(1L, minimum.capacity());
        assertEquals(1L, minimum.availableTokens());
        assertTrue(minimum.tryAcquire());
        assertEquals(0L, minimum.availableTokens());
    }

    @Test
    void constructorRejectsZeroOrNegativeCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(0, 1, 1, clock::get));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(-1, 1, 1, clock::get));
    }

    @Test
    void constructorRejectsZeroOrNegativeRefillTokens() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(5, 0, 1, clock::get));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(5, -1, 1, clock::get));
    }

    @Test
    void constructorRejectsZeroOrNegativeRefillPeriod() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(5, 1, 0, clock::get));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(5, 1, -1, clock::get));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class,
                () -> new TokenBucketRateLimiter(5, 1, 1, null));
    }

    @Test
    void tryAcquireConsumesOneToken() {
        assertTrue(limiter.tryAcquire());
        assertEquals(4L, limiter.availableTokens());

        assertTrue(limiter.tryAcquire());
        assertEquals(3L, limiter.availableTokens());
    }

    @Test
    void tryAcquireMultiplePermitsConsumesExactlyRequestedAmount() {
        assertTrue(limiter.tryAcquire(3));
        assertEquals(2L, limiter.availableTokens());

        assertTrue(limiter.tryAcquire(2));
        assertEquals(0L, limiter.availableTokens());
    }

    @Test
    void tryAcquireReturnsFalseWhenInsufficientTokensRemain() {
        assertTrue(limiter.tryAcquire(4));

        assertFalse(limiter.tryAcquire(2));
        assertEquals(1L, limiter.availableTokens());
    }

    @Test
    void failedAcquisitionDoesNotConsumeTokens() {
        assertTrue(limiter.tryAcquire(4));

        assertFalse(limiter.tryAcquire(2));
        assertEquals(1L, limiter.availableTokens());

        assertTrue(limiter.tryAcquire());
        assertEquals(0L, limiter.availableTokens());
    }

    @Test
    void tryAcquireRejectsZeroPermits() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.tryAcquire(0));
        assertEquals(5L, limiter.availableTokens());
    }

    @Test
    void tryAcquireRejectsNegativePermits() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.tryAcquire(-1));
        assertEquals(5L, limiter.availableTokens());
    }

    @Test
    void tryAcquireRejectsPermitsGreaterThanCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.tryAcquire(6));
        assertEquals(5L, limiter.availableTokens());
    }

    @Test
    void refillDoesNotOccurBeforeOneFullPeriod() {
        assertTrue(limiter.tryAcquire(5));
        clock.set(99L);

        assertEquals(0L, limiter.availableTokens());
    }

    @Test
    void refillOccursAfterExactlyOneFullPeriod() {
        assertTrue(limiter.tryAcquire(5));
        clock.set(100L);

        assertEquals(2L, limiter.availableTokens());
    }

    @Test
    void refillOccursInDiscreteBatches() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(100L);
        assertEquals(2L, limiter.availableTokens());

        clock.set(200L);
        assertEquals(4L, limiter.availableTokens());

        clock.set(300L);
        assertEquals(5L, limiter.availableTokens());
    }

    @Test
    void partialPeriodIsPreservedAcrossRefills() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(150L);
        assertEquals(2L, limiter.availableTokens());

        clock.set(199L);
        assertEquals(2L, limiter.availableTokens());

        clock.set(200L);
        assertEquals(4L, limiter.availableTokens());
    }

    @Test
    void multipleElapsedPeriodsAddMultipleBatches() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(250L);
        assertEquals(4L, limiter.availableTokens());
    }

    @Test
    void refillNeverExceedsCapacity() {
        assertTrue(limiter.tryAcquire(3));
        assertEquals(2L, limiter.availableTokens());

        clock.set(1000L);

        assertEquals(5L, limiter.availableTokens());
    }

    @Test
    void elapsedTimeWhileBucketIsFullDoesNotAccumulateExtraTokens() {
        clock.set(1000L);
        assertEquals(5L, limiter.availableTokens());

        assertTrue(limiter.tryAcquire(5));
        assertEquals(0L, limiter.availableTokens());

        clock.set(1099L);
        assertEquals(0L, limiter.availableTokens());

        clock.set(1100L);
        assertEquals(2L, limiter.availableTokens());
    }

    @Test
    void refillOccursLazilyWhenTryingToAcquire() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(100L);
        assertTrue(limiter.tryAcquire(2));
        assertEquals(0L, limiter.availableTokens());
    }

    @Test
    void refillOccursLazilyWhenCalculatingAvailability() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(200L);
        assertEquals(4L, limiter.availableTokens());
    }

    @Test
    void refillOccursLazilyWhenCalculatingWaitTime() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(100L);
        assertEquals(0L, limiter.nanosUntilAvailable(2));
        assertEquals(0L, limiter.availableTokens());
    }

    @Test
    void clockMovingBackwardsDoesNotRefillOrChangeReferenceTime() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(150L);
        assertEquals(2L, limiter.availableTokens());

        clock.set(50L);
        assertEquals(2L, limiter.availableTokens());

        clock.set(99L);
        assertEquals(2L, limiter.availableTokens());

        clock.set(100L);
        assertEquals(4L, limiter.availableTokens());
    }

    @Test
    void clockMovingBackwardsDoesNotCausePrematureRefill() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(80L);
        assertEquals(0L, limiter.availableTokens());

        clock.set(-10L);
        assertEquals(0L, limiter.availableTokens());

        clock.set(99L);
        assertEquals(0L, limiter.availableTokens());

        clock.set(100L);
        assertEquals(2L, limiter.availableTokens());
    }

    @Test
    void nanosUntilAvailableReturnsZeroWhenEnoughTokensAreAvailable() {
        assertEquals(0L, limiter.nanosUntilAvailable(1));
        assertEquals(0L, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableCalculatesWaitForOneRefillBatch() {
        assertTrue(limiter.tryAcquire(5));

        assertEquals(100L, limiter.nanosUntilAvailable(1));
        assertEquals(100L, limiter.nanosUntilAvailable(2));
    }

    @Test
    void nanosUntilAvailableCalculatesWaitForMultipleRefillBatches() {
        assertTrue(limiter.tryAcquire(5));

        assertEquals(200L, limiter.nanosUntilAvailable(3));
        assertEquals(200L, limiter.nanosUntilAvailable(4));
        assertEquals(300L, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableAccountsForElapsedPartialPeriod() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(60L);
        assertEquals(40L, limiter.nanosUntilAvailable(1));

        clock.set(150L);
        assertEquals(50L, limiter.nanosUntilAvailable(3));
    }

    @Test
    void nanosUntilAvailableAccountsForRefillsAlreadyApplied() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(150L);
        assertEquals(0L, limiter.nanosUntilAvailable(2));
        assertEquals(50L, limiter.nanosUntilAvailable(3));
        assertEquals(150L, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableRejectsZeroPermits() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.nanosUntilAvailable(0));
    }

    @Test
    void nanosUntilAvailableRejectsNegativePermits() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.nanosUntilAvailable(-1));
    }

    @Test
    void nanosUntilAvailableRejectsPermitsGreaterThanCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.nanosUntilAvailable(6));
    }

    @ParameterizedTest
    @ValueSource(longs = {1L, 2L, 3L, 4L, 5L})
    void permitsWithinCapacityAreValid(long permits) {
        assertDoesNotThrow(() -> limiter.tryAcquire(permits));
        assertDoesNotThrow(() -> limiter.nanosUntilAvailable(permits));
    }

    @Test
    void invalidAcquisitionDoesNotConsumeTokensOrAdvanceRefillState() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.tryAcquire(0));

        clock.set(100L);
        assertEquals(5L, limiter.availableTokens());
    }

    @Test
    void constructorUsesClockValueAsInitialReferenceTime() {
        clock.set(500L);
        TokenBucketRateLimiter custom =
                new TokenBucketRateLimiter(3, 1, 100, clock::get);

        assertEquals(3L, custom.availableTokens());

        assertTrue(custom.tryAcquire(3));
        clock.set(599L);
        assertEquals(0L, custom.availableTokens());

        clock.set(600L);
        assertEquals(1L, custom.availableTokens());
    }

    @Test
    void largeElapsedTimeSaturatesBucketWithoutOverflowingTokenCount() {
        TokenBucketRateLimiter large =
                new TokenBucketRateLimiter(
                        Long.MAX_VALUE, Long.MAX_VALUE, 1, clock::get);

        assertTrue(large.tryAcquire(Long.MAX_VALUE));
        assertEquals(0L, large.availableTokens());

        clock.set(Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, large.availableTokens());
    }

    @Test
    void refillTokensGreaterThanRemainingCapacityOnlyFillRemainingCapacity() {
        TokenBucketRateLimiter custom =
                new TokenBucketRateLimiter(3, 10, 100, clock::get);

        assertTrue(custom.tryAcquire(3));
        clock.set(100L);

        assertEquals(3L, custom.availableTokens());
    }

    @Test
    void failedAcquisitionStillProcessesElapsedRefill() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(100L);
        assertFalse(limiter.tryAcquire(3));
        assertEquals(2L, limiter.availableTokens());
    }

    @Test
    void refillRetainsRemainderAfterSeveralPeriods() {
        assertTrue(limiter.tryAcquire(5));

        clock.set(250L);
        assertEquals(4L, limiter.availableTokens());

        assertTrue(limiter.tryAcquire(4));
        assertEquals(0L, limiter.availableTokens());

        clock.set(299L);
        assertEquals(0L, limiter.availableTokens());

        clock.set(300L);
        assertEquals(2L, limiter.availableTokens());
    }
}
