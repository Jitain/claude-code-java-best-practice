package dev.jitain.examples;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * Bounded retries with exponential backoff and jitter.
 *
 * Rules that matter: cap the attempts, cap the total time, add jitter so
 * clients do not retry in lockstep, and only retry failures that can
 * plausibly succeed next time (timeouts, 503s) — never validation errors.
 * Retrying a non-idempotent operation without an idempotency key can apply
 * its effect twice; pair this with {@link IdempotencyKeyStore}.
 */
public final class RetryWithBackoff {

    private RetryWithBackoff() {
    }

    public static <T> T execute(
            Supplier<T> operation,
            int maxAttempts,
            Duration initialDelay,
            Duration maxDelay) {
        Objects.requireNonNull(operation, "operation");
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }
        RuntimeException lastFailure = null;
        Duration delay = initialDelay;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return operation.get();
            } catch (RuntimeException failure) {
                lastFailure = failure;
                if (attempt == maxAttempts) {
                    break;
                }
                sleep(withJitter(delay));
                delay = min(delay.multipliedBy(2), maxDelay);
            }
        }
        throw lastFailure;
    }

    private static Duration withJitter(Duration delay) {
        long millis = delay.toMillis();
        long jitter = ThreadLocalRandom.current().nextLong(millis / 2 + 1);
        return Duration.ofMillis(millis / 2 + jitter);
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted during retry backoff", e);
        }
    }

    public static void main(String[] args) {
        AtomicCounter attempts = new AtomicCounter();
        String result = execute(
                () -> {
                    if (attempts.increment() < 3) {
                        throw new IllegalStateException("transient failure");
                    }
                    return "ok";
                },
                5, Duration.ofMillis(10), Duration.ofMillis(100));

        if (!"ok".equals(result) || attempts.value() != 3) {
            throw new AssertionError("expected success on third attempt");
        }

        boolean gaveUp = false;
        try {
            execute(
                    () -> {
                        throw new IllegalStateException("always fails");
                    },
                    2, Duration.ofMillis(1), Duration.ofMillis(5));
        } catch (IllegalStateException expected) {
            gaveUp = true;
        }
        if (!gaveUp) {
            throw new AssertionError("expected failure after max attempts");
        }
        System.out.println("RetryWithBackoff: all checks passed");
    }

    /** Tiny mutable counter so the example stays dependency-free. */
    private static final class AtomicCounter {
        private int value;

        int increment() {
            return ++value;
        }

        int value() {
            return value;
        }
    }
}
