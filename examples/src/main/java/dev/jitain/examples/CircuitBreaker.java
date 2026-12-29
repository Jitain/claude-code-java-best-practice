package dev.jitain.examples;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A thread-safe, single-process circuit breaker for a dependency call.
 *
 * <p>This is a teaching example, not a production resilience library.
 * Production services should use a maintained library such as Resilience4j
 * and combine circuit breaking with timeouts, bulkheads, and metrics. Deciding
 * which exceptions count as dependency failures is a policy decision: for
 * example, dependency 5xx responses and timeouts usually count, while client
 * 4xx errors usually should not.</p>
 */
public final class CircuitBreaker {

    public enum State {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    private final int failureThreshold;
    private final Duration openDuration;
    private final int halfOpenPermittedCalls;
    private final Clock clock;

    private State state = State.CLOSED;
    private int consecutiveFailures;
    private Instant openedAt;
    private int halfOpenCallsStarted;
    private int halfOpenSuccesses;

    public CircuitBreaker(
            int failureThreshold,
            Duration openDuration,
            int halfOpenPermittedCalls) {
        this(failureThreshold, openDuration, halfOpenPermittedCalls, Clock.systemUTC());
    }

    public CircuitBreaker(
            int failureThreshold,
            Duration openDuration,
            int halfOpenPermittedCalls,
            Clock clock) {
        if (failureThreshold < 1) {
            throw new IllegalArgumentException("failureThreshold must be >= 1");
        }
        if (halfOpenPermittedCalls < 1) {
            throw new IllegalArgumentException("halfOpenPermittedCalls must be >= 1");
        }
        this.openDuration = Objects.requireNonNull(openDuration, "openDuration");
        if (openDuration.isNegative() || openDuration.isZero()) {
            throw new IllegalArgumentException("openDuration must be positive");
        }
        this.clock = Objects.requireNonNull(clock, "clock");
        this.failureThreshold = failureThreshold;
        this.halfOpenPermittedCalls = halfOpenPermittedCalls;
    }

    /**
     * Executes an action if the breaker permits a call.
     *
     * <p>The action runs outside the breaker lock. Runtime exceptions and
     * errors are treated as failures and rethrown unchanged.</p>
     *
     * @throws CircuitBreakerOpenException when the breaker is open or all
     *         permitted half-open probes have already started
     */
    public <T> T execute(Supplier<T> action) {
        Objects.requireNonNull(action, "action");
        boolean probe = acquirePermission();

        try {
            T result = action.get();
            recordSuccess(probe);
            return result;
        } catch (RuntimeException | Error failure) {
            recordFailure(probe);
            throw failure;
        }
    }

    /** Returns the current state, advancing OPEN to HALF_OPEN when its timer elapsed. */
    public synchronized State state() {
        refreshOpenState();
        return state;
    }

    private synchronized boolean acquirePermission() {
        refreshOpenState();
        if (state == State.OPEN) {
            throw new CircuitBreakerOpenException("Circuit breaker is OPEN");
        }
        if (state == State.HALF_OPEN) {
            if (halfOpenCallsStarted >= halfOpenPermittedCalls) {
                throw new CircuitBreakerOpenException(
                        "Circuit breaker has no remaining half-open probe permits");
            }
            halfOpenCallsStarted++;
            return true;
        }
        return false;
    }

    private void refreshOpenState() {
        if (state == State.OPEN
                && !clock.instant().isBefore(openedAt)
                && Duration.between(openedAt, clock.instant()).compareTo(openDuration) >= 0) {
            state = State.HALF_OPEN;
            halfOpenCallsStarted = 0;
            halfOpenSuccesses = 0;
        }
    }

    private synchronized void recordSuccess(boolean probe) {
        if (probe) {
            if (state == State.HALF_OPEN) {
                halfOpenSuccesses++;
                if (halfOpenSuccesses == halfOpenPermittedCalls) {
                    close();
                }
            }
        } else if (state == State.CLOSED) {
            consecutiveFailures = 0;
        }
    }

    private synchronized void recordFailure(boolean probe) {
        if (probe) {
            if (state == State.HALF_OPEN) {
                open();
            }
        } else if (state == State.CLOSED) {
            consecutiveFailures++;
            if (consecutiveFailures >= failureThreshold) {
                open();
            }
        }
    }

    private void open() {
        state = State.OPEN;
        openedAt = clock.instant();
        consecutiveFailures = 0;
        halfOpenCallsStarted = 0;
        halfOpenSuccesses = 0;
    }

    private void close() {
        state = State.CLOSED;
        consecutiveFailures = 0;
        openedAt = null;
        halfOpenCallsStarted = 0;
        halfOpenSuccesses = 0;
    }

    /** Raised when a call is rejected because the breaker does not permit it. */
    public static final class CircuitBreakerOpenException extends IllegalStateException {
        public CircuitBreakerOpenException(String message) {
            super(message);
        }
    }

    public static void main(String[] args) {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        CircuitBreaker breaker = new CircuitBreaker(2, Duration.ofSeconds(10), 1, clock);

        check("ok".equals(breaker.execute(() -> "ok")), "successful action should pass through");
        expectFailure(() -> breaker.execute(() -> {
            throw new IllegalStateException("first failure");
        }));
        check(breaker.state() == State.CLOSED, "one failure should remain closed");
        check("recovered".equals(breaker.execute(() -> "recovered")),
                "successful action should pass through after a failure");
        expectFailure(() -> breaker.execute(() -> {
            throw new IllegalStateException("failure after reset");
        }));
        check(breaker.state() == State.CLOSED, "success should reset consecutive failures");

        expectFailure(() -> breaker.execute(() -> {
            throw new IllegalArgumentException("threshold failure");
        }));
        check(breaker.state() == State.OPEN, "threshold failures should open the breaker");

        int[] invocations = {0};
        expectOpen(() -> breaker.execute(() -> {
            invocations[0]++;
            return "must not run";
        }));
        check(invocations[0] == 0, "open breaker must not invoke the action");

        clock.advance(Duration.ofSeconds(11));
        check(breaker.state() == State.HALF_OPEN, "elapsed open duration should allow probing");
        check("probe-ok".equals(breaker.execute(() -> "probe-ok")),
                "successful half-open probe should return its result");
        check(breaker.state() == State.CLOSED, "successful probe should close the breaker");

        expectFailure(() -> breaker.execute(() -> {
            throw new IllegalStateException("open again");
        }));
        expectFailure(() -> breaker.execute(() -> {
            throw new IllegalStateException("threshold reached again");
        }));
        check(breaker.state() == State.OPEN, "second threshold should open the breaker");

        clock.advance(Duration.ofSeconds(10));
        expectFailure(() -> breaker.execute(() -> {
            throw new IllegalStateException("failed probe");
        }));
        check(breaker.state() == State.OPEN, "failed half-open probe should reopen the breaker");
        expectOpen(() -> breaker.execute(() -> "blocked"));

        expectIllegalArgument(() -> new CircuitBreaker(0, Duration.ofSeconds(1), 1, clock));
        expectIllegalArgument(() -> new CircuitBreaker(1, Duration.ZERO, 1, clock));
        expectIllegalArgument(() -> new CircuitBreaker(1, Duration.ofSeconds(-1), 1, clock));
        expectIllegalArgument(() -> new CircuitBreaker(1, Duration.ofSeconds(1), 0, clock));
        expectNullPointer(() -> new CircuitBreaker(1, null, 1, clock));
        expectNullPointer(() -> new CircuitBreaker(1, Duration.ofSeconds(1), 1, null));

        System.out.println("CircuitBreaker: all checks passed");
    }

    private static void expectFailure(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException expected) {
            return;
        }
        throw new AssertionError("expected action failure");
    }

    private static void expectOpen(Runnable action) {
        try {
            action.run();
        } catch (CircuitBreakerOpenException expected) {
            return;
        }
        throw new AssertionError("expected CircuitBreakerOpenException");
    }

    private static void expectIllegalArgument(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("expected IllegalArgumentException");
    }

    private static void expectNullPointer(Runnable action) {
        try {
            action.run();
        } catch (NullPointerException expected) {
            return;
        }
        throw new AssertionError("expected NullPointerException");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant current) {
            this.current = current;
        }

        private void advance(Duration duration) {
            current = current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
