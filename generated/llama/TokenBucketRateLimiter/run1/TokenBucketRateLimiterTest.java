package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

class TokenBucketRateLimiterTest {

    static final class MutableClock implements LongSupplier {
        long time;
        MutableClock(long t) { this.time = t; }
        @Override public long getAsLong() { return time; }
        void advance(long delta) { time += delta; }
        void set(long t) { time = t; }
    }

    // ---- constructor validation ----

    @Test
    void constructor_validArguments_startsFull() {
        MutableClock clock = new MutableClock(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        assertEquals(10, limiter.capacity());
        assertEquals(10, limiter.availableTokens());
    }

    @Test
    void constructor_nullClock_throwsNPE() {
        assertThrows(NullPointerException.class,
                () -> new TokenBucketRateLimiter(10, 1, 100, null));
    }

    @Test
    void constructor_capacityLessThanOne_throwsIAE() {
        MutableClock clock = new MutableClock(0);
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(0, 1, 100, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(-1, 1, 100, clock));
    }

    @Test
    void constructor_refillTokensLessThanOne_throwsIAE() {
        MutableClock clock = new MutableClock(0);
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(10, 0, 100, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(10, -5, 100, clock));
    }

    @Test
    void constructor_refillPeriodLessThanOne_throwsIAE() {
        MutableClock clock = new MutableClock(0);
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(10, 1, 0, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(10, 1, -1, clock));
    }

    // ---- basic acquire ----

    @Test
    void tryAcquire_singleDecrements() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1, 100, clock);
        assertTrue(limiter.tryAcquire());
        assertEquals(2, limiter.availableTokens());
        assertTrue(limiter.tryAcquire(2));
        assertEquals(0, limiter.availableTokens());
    }

    @Test
    void tryAcquire_defaultIsOne() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1, 100, clock);
        assertTrue(limiter.tryAcquire());
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire());
    }

    @Test
    void tryAcquire_exactCapacity() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertTrue(limiter.tryAcquire(5));
        assertEquals(0, limiter.availableTokens());
        assertFalse(limiter.tryAcquire(1));
    }

    @Test
    void tryAcquire_allOrNothing_doesNotConsumeOnFailure() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        limiter.tryAcquire(3); // left 2
        assertFalse(limiter.tryAcquire(3));
        assertEquals(2, limiter.availableTokens());
        assertTrue(limiter.tryAcquire(2));
    }

    @Test
    void tryAcquire_permitsValidation() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(-1));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(6));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(Long.MAX_VALUE));
    }

    @Test
    void capacity_returnsConfigured() {
        MutableClock clock = new MutableClock(123);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(42, 7, 1000, clock);
        assertEquals(42, limiter.capacity());
    }

    // ---- refill behavior ----

    @Test
    void refill_discrete_onePeriod() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
        assertTrue(limiter.tryAcquire(10));
        assertEquals(0, limiter.availableTokens());
        clock.advance(99);
        assertEquals(0, limiter.availableTokens());
        clock.advance(1); // 100 total
        assertEquals(3, limiter.availableTokens());
    }

    @Test
    void refill_partialPeriodKept_javadocExample() {
        MutableClock clock = new MutableClock(0);
        // period 100 ns, advance 150 adds one batch, another 50 adds next batch
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1, 100, clock);
        limiter.tryAcquire(10);
        assertEquals(0, limiter.availableTokens());

        clock.advance(150);
        assertEquals(1, limiter.availableTokens());
        // after first refill, lastRefill should be 100, not 150, so 50ns leftover remains
        assertTrue(limiter.tryAcquire(1));
        assertEquals(0, limiter.availableTokens());

        clock.advance(50); // now 200 total, should trigger second batch
        assertEquals(1, limiter.availableTokens());
    }

    @Test
    void refill_multiplePeriods() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(20, 2, 100, clock);
        limiter.tryAcquire(20);
        clock.advance(350);
        assertEquals(6, limiter.availableTokens()); // 3 periods *2
        clock.advance(50); // 400
        assertEquals(8, limiter.availableTokens());
    }

    @Test
    void refill_doesNotExceedCapacity() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 10, 100, clock);
        limiter.tryAcquire(2); // 3 left
        clock.advance(100);
        assertEquals(5, limiter.availableTokens()); // capped, not 13
    }

    @Test
    void refill_refillTokensLargerThanCapacity() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 100, 10, clock);
        limiter.tryAcquire(5);
        clock.advance(10);
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void refill_largeElapsed_saturatesToCapacityWithoutOverflow() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        limiter.tryAcquire(10);
        assertEquals(0, limiter.availableTokens());
        clock.advance(Long.MAX_VALUE / 2);
        // should not overflow, should just fill to capacity
        assertEquals(10, limiter.availableTokens());
        assertTrue(limiter.tryAcquire(10));
    }

    @Test
    void refill_overflowProtection_periodsTimesRefillTokensWouldOverflow() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, Long.MAX_VALUE / 2, 1, clock);
        limiter.tryAcquire(10);
        clock.advance(3); // periods=3, periods*refillTokens would overflow
        assertEquals(10, limiter.availableTokens());
    }

    @Test
    void refill_clockBackwards_noTokensAdded() {
        MutableClock clock = new MutableClock(1000);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 5, 100, clock);
        limiter.tryAcquire(10);
        assertEquals(0, limiter.availableTokens());
        clock.set(500); // backwards
        assertEquals(0, limiter.availableTokens());
        // lastRefill should not have moved; going back forward still needs to pass original ref
        clock.set(1099);
        assertEquals(0, limiter.availableTokens());
        clock.set(1100);
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void refill_clockBackwards_referenceNotChanged_resumesCorrectly() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 1, 100, clock);
        limiter.tryAcquire(10);
        clock.set(-50);
        assertEquals(0, limiter.availableTokens());
        clock.set(0);
        assertEquals(0, limiter.availableTokens());
        clock.set(100);
        assertEquals(1, limiter.availableTokens());
        clock.set(50); // backwards again within current period
        assertEquals(1, limiter.availableTokens()); // no loss
        clock.set(200);
        assertEquals(2, limiter.availableTokens());
    }

    @Test
    void refill_availableTokensTriggersRefill() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 5, 100, clock);
        limiter.tryAcquire(10);
        clock.advance(100);
        // availableTokens should cause refill lazily
        assertEquals(5, limiter.availableTokens());
    }

    // ---- nanosUntilAvailable ----

    @Test
    void nanosUntilAvailable_whenAvailable_returnsZero() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertEquals(0, limiter.nanosUntilAvailable(1));
        assertEquals(0, limiter.nanosUntilAvailable(5));
        limiter.tryAcquire(3);
        assertEquals(0, limiter.nanosUntilAvailable(2));
    }

    @Test
    void nanosUntilAvailable_whenNotAvailable_calculates() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        limiter.tryAcquire(10); // 0 left
        // need 2 tokens, refill 2 per 100 => 1 period => 100 nanos
        assertEquals(100, limiter.nanosUntilAvailable(2));
        // need 3 tokens => ceil(3/2)=2 periods => 200
        assertEquals(200, limiter.nanosUntilAvailable(3));
        // need 10 tokens => ceil(10/2)=5 => 500
        assertEquals(500, limiter.nanosUntilAvailable(10));
    }

    @Test
    void nanosUntilAvailable_withPartialPeriod() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 2, 100, clock);
        limiter.tryAcquire(10);
        clock.advance(30); // 30 into period
        // missing 2, need 1 period => 100 -30 =70
        assertEquals(70, limiter.nanosUntilAvailable(2));
        clock.advance(40); // 70 into period
        assertEquals(30, limiter.nanosUntilAvailable(2));
        // missing 3, need 2 periods => 200-70=130
        assertEquals(130, limiter.nanosUntilAvailable(3));
    }

    @Test
    void nanosUntilAvailable_ceilingDivision() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
        limiter.tryAcquire(10);
        // missing 1 => ceil(1/3)=1 =>100
        assertEquals(100, limiter.nanosUntilAvailable(1));
        // missing 4 => ceil(4/3)=2 =>200
        assertEquals(200, limiter.nanosUntilAvailable(4));
        // missing 6 => ceil(6/3)=2 =>200
        assertEquals(200, limiter.nanosUntilAvailable(6));
        // missing 7 => ceil(7/3)=3 =>300
        assertEquals(300, limiter.nanosUntilAvailable(7));
    }

    @Test
    void nanosUntilAvailable_afterClockBackwards() {
        MutableClock clock = new MutableClock(1000);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 5, 100, clock);
        limiter.tryAcquire(10);
        clock.set(900); // backwards
        // elapsedInCurrentPeriod = max(0, -100) =0
        // periodsNeeded for 5 tokens: 1 => 100-0=100
        assertEquals(100, limiter.nanosUntilAvailable(5));
        assertEquals(0, limiter.availableTokens()); // still 0
    }

    @Test
    void nanosUntilAvailable_permitsValidation() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 1, 100, clock);
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(-1));
        assertThrows(IllegalArgumentException.class, () -> limiter.nanosUntilAvailable(6));
    }

    @Test
    void nanosUntilAvailable_triggersRefill() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 5, 100, clock);
        limiter.tryAcquire(10);
        clock.advance(100);
        // nanosUntilAvailable calls refill, so should now be available
        assertEquals(0, limiter.nanosUntilAvailable(5));
        assertEquals(5, limiter.availableTokens());
    }

    @Test
    void sequence_acquireRefillAcquire() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(10, 3, 100, clock);
        assertTrue(limiter.tryAcquire(6)); // 4 left
        assertEquals(4, limiter.availableTokens());
        clock.advance(100);
        assertEquals(7, limiter.availableTokens()); // 4+3
        assertTrue(limiter.tryAcquire(7));
        assertEquals(0, limiter.availableTokens());
        assertEquals(100, limiter.nanosUntilAvailable(1));
        clock.advance(100);
        assertTrue(limiter.tryAcquire(1));
    }

    @Test
    void lastRefillNanos_preservesLeftover_acrossMultipleCalls() {
        MutableClock clock = new MutableClock(0);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(100, 10, 1000, clock);
        limiter.tryAcquire(100);
        // 2500 ns elapsed => 2 periods, 20 tokens, leftover 500
        clock.advance(2500);
        assertEquals(20, limiter.availableTokens());
        // 500 leftover + 500 => 1000 => another period
        clock.advance(500);
        assertEquals(30, limiter.availableTokens());
    }
}
