package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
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
        assertEquals(5, limiter.capacity());
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void constructorAcceptsMinimumValidValues() {
        TokenBucketRateLimiter minimum = new TokenBucketRateLimiter(
                1, 1, 1, clock::get);

        assertEquals(1, minimum.capacity());
        assertEquals(1, minimum.availableTokens());
    }

    @Test
    void constructorRejectsZeroOrNegativeCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(0, 1, 100, clock::get));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(-1, 1, 100, clock::get));
    }

    @Test
    void constructorRejectsZeroOrNegativeRefillTokens() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(5, 0, 100, clock::get));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(5, -1, 100, clock::get));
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
                () -> new TokenBucketRateLimiter(5, 1, 100, null));
    }

    @Test
    void tryAcquireConsumesOneToken() {
        assertTrue(limiter.tryAcquire());
        assertEquals(4, limiter.availableTokens());
    }

    @Test
    void tryAcquireMultiplePermitsConsumesExactlyRequestedAmount() {
        assertTrue(limiter.tryAcquire(3));
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void tryAcquireCanConsumeEntireBucket() {
        assertTrue(limiter.tryAcquire(5));
        assertEquals(0, limiter.availableTokens());
        assertFalse(limiter.tryAcquire());
    }

    @Test
    void tryAcquireReturnsFalseWhenInsufficientTokensAndConsumesNothing() {
        assertTrue(limiter.tryAcquire(4));

        assertFalse(limiter.tryAcquire(2));
        assertEquals(1, limiter.availableTokens());
    }

    @Test
    void failedAcquisitionDoesNotPreventLaterSuccessfulAcquisition() {
        assertTrue(limiter.tryAcquire(5));
        assertFalse(limiter.tryAcquire(2));

        clock.set(100L);

        assertTrue(limiter.tryAcquire(2));
        assertEquals(0, limiter.availableTokens());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -10})
    void tryAcquireRejectsNonPositivePermits(long permits) {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.tryAcquire(permits));
    }

    @Test
    void tryAcquireRejectsPermitsGreaterThanCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.tryAcquire(6));
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void availableTokensDoesNotRefillBeforeFullPeriod() {
        limiter.tryAcquire(5);

        clock.set(99L);

        assertEquals(0, limiter.availableTokens());
    }

    @Test
    void availableTokensRefillsAtExactPeriodBoundary() {
        limiter.tryAcquire(5);

        clock.set(100L);

        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void refillPreservesPartialPeriodAcrossCalls() {
        limiter.tryAcquire(5);

        clock.set(150L);
        assertEquals(2, limiter.availableTokens());

        clock.set(199L);
        assertEquals(2, limiter.availableTokens());

        clock.set(200L);
        assertEquals(4, limiter.availableTokens());
    }

    @Test
    void refillAddsMultipleBatchesAfterLongElapsedTime() {
        limiter.tryAcquire(5);

        clock.set(250L);

        assertEquals(4, limiter.availableTokens());
    }

    @Test
    void refillNeverExceedsCapacity() {
        clock.set(10_000L);

        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void refillAfterPartialConsumptionSaturatesAtCapacity() {
        assertTrue(limiter.tryAcquire(2));
        assertEquals(3, limiter.availableTokens());

        clock.set(100L);

        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void refillOccursLazilyWhenTryAcquireIsCalled() {
        limiter.tryAcquire(5);
        clock.set(100L);

        assertTrue(limiter.tryAcquire(2));
        assertEquals(0, limiter.availableTokens());
    }

    @Test
    void refillOccursLazilyWhenNanosUntilAvailableIsCalled() {
        limiter.tryAcquire(5);
        clock.set(100L);

        assertEquals(0, limiter.nanosUntilAvailable(2));
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void clockMovingBackwardsDoesNotAddTokensOrChangeReferenceTime() {
        limiter.tryAcquire(5);

        clock.set(150L);
        assertEquals(2, limiter.availableTokens());

        clock.set(50L);
        assertEquals(2, limiter.availableTokens());

        clock.set(199L);
        assertEquals(2, limiter.availableTokens());

        clock.set(200L);
        assertEquals(4, limiter.availableTokens());
    }

    @Test
    void repeatedBackwardsClockMovementDoesNotCausePrematureRefill() {
        limiter.tryAcquire(5);

        clock.set(100L);
        assertEquals(2, limiter.availableTokens());

        clock.set(20L);
        assertEquals(2, limiter.availableTokens());

        clock.set(199L);
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void nanosUntilAvailableReturnsZeroWhenPermitsAreAvailable() {
        assertEquals(0, limiter.nanosUntilAvailable(1));
        assertEquals(0, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableReturnsTimeUntilNextRefill() {
        limiter.tryAcquire(5);

        assertEquals(100, limiter.nanosUntilAvailable(1));
        assertEquals(100, limiter.nanosUntilAvailable(2));
    }

    @Test
    void nanosUntilAvailableAccountsForElapsedPartialPeriod() {
        limiter.tryAcquire(5);

        clock.set(40L);

        assertEquals(60, limiter.nanosUntilAvailable(1));

        clock.set(99L);

        assertEquals(1, limiter.nanosUntilAvailable(1));
    }

    @Test
    void nanosUntilAvailableAccountsForMultipleRequiredBatches() {
        limiter.tryAcquire(5);

        assertEquals(200, limiter.nanosUntilAvailable(3));
        assertEquals(300, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableUsesCeilingDivisionForRefillBatches() {
        TokenBucketRateLimiter custom = new TokenBucketRateLimiter(
                10, 3, 50, clock::get);

        custom.tryAcquire(10);

        assertEquals(50, custom.nanosUntilAvailable(1));
        assertEquals(50, custom.nanosUntilAvailable(3));
        assertEquals(100, custom.nanosUntilAvailable(4));
        assertEquals(100, custom.nanosUntilAvailable(6));
        assertEquals(200, custom.nanosUntilAvailable(10));
    }

    @Test
    void nanosUntilAvailableReflectsRefillPerformedByItsOwnCall() {
        limiter.tryAcquire(5);
        clock.set(150L);

        assertEquals(0, limiter.nanosUntilAvailable(2));
        assertEquals(50, limiter.nanosUntilAvailable(3));
        assertEquals(50, limiter.nanosUntilAvailable(4));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -5})
    void nanosUntilAvailableRejectsNonPositivePermits(long permits) {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.nanosUntilAvailable(permits));
    }

    @Test
    void nanosUntilAvailableRejectsPermitsGreaterThanCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.nanosUntilAvailable(6));
    }

    @Test
    void invalidPermitsDoNotConsumeTokens() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.tryAcquire(0));

        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void capacityRemainsConstantAfterRefillsAndAcquisitions() {
        assertEquals(5, limiter.capacity());

        limiter.tryAcquire(3);
        clock.set(500L);

        assertEquals(5, limiter.availableTokens());
        assertEquals(5, limiter.capacity());
    }

    @Test
    void customClockInitialValueIsUsedAsReferenceTime() {
        clock.set(1_000L);

        TokenBucketRateLimiter custom = new TokenBucketRateLimiter(
                3, 1, 100, clock::get);

        assertEquals(3, custom.availableTokens());

        custom.tryAcquire(3);
        clock.set(1_099L);
        assertEquals(0, custom.availableTokens());

        clock.set(1_100L);
        assertEquals(1, custom.availableTokens());
    }

    @Test
    void oneTokenCapacityRefillsCorrectly() {
        TokenBucketRateLimiter single = new TokenBucketRateLimiter(
                1, 1, 10, clock::get);

        assertTrue(single.tryAcquire());
        assertFalse(single.tryAcquire());

        clock.set(9L);
        assertEquals(0, single.availableTokens());

        clock.set(10L);
        assertEquals(1, single.availableTokens());
    }

    @Test
    void refillTokensGreaterThanCapacitySaturateBucket() {
        TokenBucketRateLimiter custom = new TokenBucketRateLimiter(
                3, 10, 100, clock::get);

        custom.tryAcquire(3);
        clock.set(100L);

        assertEquals(3, custom.availableTokens());
    }

    @Test
    void largeElapsedTimeSaturatesWithoutTokenAdditionOverflow() {
        TokenBucketRateLimiter custom = new TokenBucketRateLimiter(
                Long.MAX_VALUE, Long.MAX_VALUE, 1, clock::get);

        assertTrue(custom.tryAcquire(Long.MAX_VALUE));

        clock.set(Long.MAX_VALUE);

        assertEquals(Long.MAX_VALUE, custom.availableTokens());
    }

    @Test
    void repeatedCallsAtSameTimeDoNotRefillAdditionalTokens() {
        limiter.tryAcquire(5);

        clock.set(100L);

        assertEquals(2, limiter.availableTokens());
        assertEquals(2, limiter.availableTokens());
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void refillTimeRemainderIsPreservedWhenBucketIsFull() {
        clock.set(150L);
        assertEquals(5, limiter.availableTokens());

        limiter.tryAcquire(5);

        clock.set(199L);
        assertEquals(0, limiter.availableTokens());

        clock.set(200L);
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void permitsEqualToCapacityCanBeAcquiredAfterRefill() {
        limiter.tryAcquire(5);

        clock.set(200L);

        assertTrue(limiter.tryAcquire(4));
        assertEquals(0, limiter.availableTokens());
    }

    @Test
    void nanosUntilAvailableReturnsCorrectDelayAfterPartialRefill() {
        limiter.tryAcquire(5);

        clock.set(100L);
        assertEquals(2, limiter.availableTokens());

        clock.set(125L);

        assertEquals(75, limiter.nanosUntilAvailable(3));
        assertEquals(175, limiter.nanosUntilAvailable(5));
    }

    @Test
    void nanosUntilAvailableAfterClockMovesBackwardsUsesNonNegativeElapsedTime() {
        limiter.tryAcquire(5);

        clock.set(50L);

        assertEquals(100, limiter.nanosUntilAvailable(1));
    }

    @Test
    void invalidOperationsThrowExpectedExceptionType() {
        Executable invalidAcquire = () -> limiter.tryAcquire(0);
        Executable invalidWait = () -> limiter.nanosUntilAvailable(6);

        assertThrows(IllegalArgumentException.class, invalidAcquire);
        assertThrows(IllegalArgumentException.class, invalidWait);
    }
}
