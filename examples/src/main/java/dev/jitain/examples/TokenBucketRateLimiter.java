package dev.jitain.examples;

import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Thread-safe token bucket with a bounded burst and fractional steady refill.
 *
 * The supplied clock must be monotonic. This limiter never waits: callers
 * decide what to do when a permit is unavailable.
 */
public final class TokenBucketRateLimiter {

    private final int capacity;
    private final double refillTokensPerNano;
    private final LongSupplier nanoTime;
    private double tokens;
    private long lastRefillNanos;

    public TokenBucketRateLimiter(int capacity, double refillTokensPerSecond) {
        this(capacity, refillTokensPerSecond, System::nanoTime);
    }

    public TokenBucketRateLimiter(
            int capacity,
            double refillTokensPerSecond,
            LongSupplier nanoTime) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be > 0");
        }
        if (!Double.isFinite(refillTokensPerSecond) || refillTokensPerSecond <= 0) {
            throw new IllegalArgumentException("refillTokensPerSecond must be finite and > 0");
        }
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        this.capacity = capacity;
        this.refillTokensPerNano = refillTokensPerSecond / 1_000_000_000.0;
        this.tokens = capacity;
        this.lastRefillNanos = nanoTime.getAsLong();
    }

    public synchronized boolean tryAcquire() {
        return tryAcquire(1);
    }

    public synchronized boolean tryAcquire(int permits) {
        if (permits <= 0 || permits > capacity) {
            throw new IllegalArgumentException("permits must be > 0 and <= capacity");
        }
        refill();
        if (tokens < permits) {
            return false;
        }
        tokens -= permits;
        return true;
    }

    private void refill() {
        long now = nanoTime.getAsLong();
        long elapsedNanos = now - lastRefillNanos;
        if (elapsedNanos <= 0) {
            return;
        }

        tokens = Math.min(capacity, tokens + elapsedNanos * refillTokensPerNano);
        lastRefillNanos = now;
    }

    public static void main(String[] args) {
        FakeClock clock = new FakeClock();
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 2.0, clock::now);

        if (!limiter.tryAcquire(3)) {
            throw new AssertionError("initial burst should allow capacity");
        }
        if (limiter.tryAcquire()) {
            throw new AssertionError("empty bucket should reject a request");
        }

        clock.advanceSeconds(0.5);
        if (!limiter.tryAcquire()) {
            throw new AssertionError("half a second should refill one token");
        }
        if (limiter.tryAcquire()) {
            throw new AssertionError("bucket should be empty after consuming refilled token");
        }

        clock.advanceSeconds(10);
        if (!limiter.tryAcquire(3)) {
            throw new AssertionError("refill should allow a full burst");
        }
        if (limiter.tryAcquire()) {
            throw new AssertionError("refill must never exceed capacity");
        }

        expectIllegalArgument(() -> new TokenBucketRateLimiter(0, 1.0, clock::now));
        expectIllegalArgument(() -> new TokenBucketRateLimiter(1, 0.0, clock::now));
        expectIllegalArgument(() -> new TokenBucketRateLimiter(1, Double.NaN, clock::now));
        expectIllegalArgument(() -> limiter.tryAcquire(0));
        expectIllegalArgument(() -> limiter.tryAcquire(4));

        System.out.println("TokenBucketRateLimiter: all checks passed");
    }

    private static void expectIllegalArgument(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("expected IllegalArgumentException");
    }

    private static final class FakeClock {
        private long nanos;

        long now() {
            return nanos;
        }

        void advanceSeconds(double seconds) {
            nanos += (long) (seconds * 1_000_000_000L);
        }
    }
}
