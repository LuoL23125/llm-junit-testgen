package edu.neu.testgen;

import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * A token-bucket rate limiter with a pluggable clock, so it can be tested without sleeping.
 *
 * <h2>Behavior</h2>
 * <ul>
 *   <li>The bucket starts <b>full</b> ({@code capacity} tokens).</li>
 *   <li>Refill is <b>discrete</b>: every full {@code refillPeriodNanos} that elapses adds
 *       {@code refillTokens} tokens, never exceeding {@code capacity}. Time left over from a
 *       partial period is kept: with a 100 ns period, advancing the clock by 150 ns adds one
 *       batch, and advancing it by another 50 ns adds the next batch.</li>
 *   <li>Refill happens lazily, at the start of every public method that reads or changes
 *       the token count.</li>
 *   <li>If the clock moves backwards, no tokens are added and the reference time is not
 *       changed; refill resumes once the clock passes the reference time again.</li>
 *   <li>{@link #tryAcquire(long)} is all-or-nothing: if fewer than {@code permits} tokens
 *       are available it returns {@code false} and consumes nothing.</li>
 * </ul>
 *
 * <p>The clock is a {@link LongSupplier} of nanoseconds, e.g. {@code System::nanoTime}.
 * Not thread-safe.
 */
public final class TokenBucketRateLimiter {

    private final long capacity;
    private final long refillTokens;
    private final long refillPeriodNanos;
    private final LongSupplier clock;
    private long tokens;
    private long lastRefillNanos;

    /**
     * @param capacity          maximum number of tokens, {@code >= 1}
     * @param refillTokens      tokens added per period, {@code >= 1}
     * @param refillPeriodNanos length of one period in nanoseconds, {@code >= 1}
     * @param clock             nanosecond time source
     * @throws IllegalArgumentException if a numeric argument is {@code < 1}
     * @throws NullPointerException     if {@code clock} is null
     */
    public TokenBucketRateLimiter(long capacity, long refillTokens, long refillPeriodNanos,
                                  LongSupplier clock) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be >= 1: " + capacity);
        }
        if (refillTokens < 1) {
            throw new IllegalArgumentException("refillTokens must be >= 1: " + refillTokens);
        }
        if (refillPeriodNanos < 1) {
            throw new IllegalArgumentException("refillPeriodNanos must be >= 1: " + refillPeriodNanos);
        }
        this.clock = Objects.requireNonNull(clock, "clock");
        this.capacity = capacity;
        this.refillTokens = refillTokens;
        this.refillPeriodNanos = refillPeriodNanos;
        this.tokens = capacity;
        this.lastRefillNanos = clock.getAsLong();
    }

    /** Same as {@code tryAcquire(1)}. */
    public boolean tryAcquire() {
        return tryAcquire(1);
    }

    /**
     * Takes {@code permits} tokens if that many are available.
     *
     * @return {@code true} if the tokens were taken, {@code false} (and nothing taken) otherwise
     * @throws IllegalArgumentException if {@code permits < 1} or {@code permits > capacity}
     */
    public boolean tryAcquire(long permits) {
        checkPermits(permits);
        refill();
        if (tokens < permits) {
            return false;
        }
        tokens -= permits;
        return true;
    }

    /** Returns the number of tokens available now (after refill). */
    public long availableTokens() {
        refill();
        return tokens;
    }

    /**
     * Returns how many nanoseconds from now until {@code permits} tokens will be available,
     * assuming nothing else consumes tokens; {@code 0} if they are available now.
     *
     * @throws IllegalArgumentException if {@code permits < 1} or {@code permits > capacity}
     */
    public long nanosUntilAvailable(long permits) {
        checkPermits(permits);
        refill();
        if (tokens >= permits) {
            return 0;
        }
        long missing = permits - tokens;
        long periodsNeeded = (missing + refillTokens - 1) / refillTokens; // ceiling division
        long elapsedInCurrentPeriod = Math.max(0, clock.getAsLong() - lastRefillNanos);
        return periodsNeeded * refillPeriodNanos - elapsedInCurrentPeriod;
    }

    public long capacity() {
        return capacity;
    }

    private void checkPermits(long permits) {
        if (permits < 1 || permits > capacity) {
            throw new IllegalArgumentException(
                    "permits must be between 1 and " + capacity + ": " + permits);
        }
    }

    private void refill() {
        long now = clock.getAsLong();
        long elapsed = now - lastRefillNanos;
        if (elapsed < refillPeriodNanos) {
            return; // includes a clock that moved backwards
        }
        long periods = elapsed / refillPeriodNanos;
        // Saturate instead of overflowing when a very long time has passed
        // 很长时间没调用时，乘法可能溢出，直接按装满处理
        long added = periods > (capacity - tokens) / refillTokens
                ? capacity - tokens
                : periods * refillTokens;
        tokens = Math.min(capacity, tokens + added);
        lastRefillNanos += periods * refillPeriodNanos;
    }
}
