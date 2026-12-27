package dev.jitain.examples;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A single-process teaching example of idempotency-key claim and result replay.
 *
 * The first caller for a key and request fingerprint runs the operation.
 * Concurrent duplicates with the same fingerprint wait for that operation and
 * receive its result; a different fingerprint is rejected as a conflict.
 * Successful results expire after the configured TTL. If an operation fails,
 * its claim is released so a later retry can execute it again.
 *
 * This in-memory implementation is not distributed or durable. Production
 * systems need a shared store, such as a database with a unique constraint or
 * Redis, and must define recovery behaviour for process and infrastructure
 * failures.
 */
public final class IdempotencyKeyStore {

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final Duration ttl;
    private final Clock clock;

    public IdempotencyKeyStore(Duration ttl, Clock clock) {
        this.ttl = Objects.requireNonNull(ttl, "ttl");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("ttl must be positive");
        }
        try {
            Instant.EPOCH.plus(ttl);
        } catch (ArithmeticException | java.time.DateTimeException exception) {
            throw new IllegalArgumentException("ttl is too large", exception);
        }
    }

    /**
     * Executes an operation once for a key/fingerprint pair and replays its
     * successful result to matching retries until the completed entry expires.
     *
     * A matching concurrent caller waits for the first operation. If that
     * operation throws, all callers waiting on that claim observe the failure;
     * the claim is removed and a subsequent call may execute again.
     *
     * @param key client-supplied idempotency key, scoped by the caller
     * @param fingerprint stable representation/hash of the request payload
     * @param operation work to perform for the first caller
     * @param <T> result type
     * @return the original result for this key and fingerprint
     * @throws Exception if the operation or a waiting caller is interrupted
     * @throws IdempotencyConflictException if the key is reused for a
     *         different request fingerprint
     */
    public <T> T execute(String key, String fingerprint, Operation<T> operation)
            throws Exception {
        requireText(key, "key");
        requireText(fingerprint, "fingerprint");
        Objects.requireNonNull(operation, "operation");

        AtomicBoolean created = new AtomicBoolean();
        Instant now = clock.instant();
        Entry entry = entries.compute(key, (ignored, existing) -> {
            if (existing == null || existing.canBeReplacedAt(now)) {
                created.set(true);
                return new Entry(fingerprint);
            }
            if (!existing.fingerprint.equals(fingerprint)) {
                throw new IdempotencyConflictException();
            }
            return existing;
        });

        if (!created.get()) {
            return awaitResult(entry);
        }

        try {
            T result = operation.run();
            entry.expiresAt = clock.instant().plus(ttl);
            entry.result.complete(result);
            return result;
        } catch (Throwable failure) {
            entry.result.completeExceptionally(failure);
            entries.remove(key, entry);
            if (failure instanceof Exception) {
                throw (Exception) failure;
            }
            if (failure instanceof Error) {
                throw (Error) failure;
            }
            throw new AssertionError("Unexpected throwable", failure);
        }
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be null or blank");
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T awaitResult(Entry entry) throws Exception {
        try {
            return (T) entry.result.get();
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw new IllegalStateException("Idempotent operation failed", cause);
        }
    }

    @FunctionalInterface
    public interface Operation<T> {
        T run() throws Exception;
    }

    /** Raised when one idempotency key is reused for a different request. */
    public static final class IdempotencyConflictException extends IllegalStateException {
        public IdempotencyConflictException() {
            super("Idempotency key is already associated with a different request fingerprint");
        }
    }

    private static final class Entry {
        private final String fingerprint;
        private final CompletableFuture<Object> result = new CompletableFuture<>();
        private volatile Instant expiresAt;

        private Entry(String fingerprint) {
            this.fingerprint = fingerprint;
        }

        private boolean canBeReplacedAt(Instant now) {
            if (result.isCompletedExceptionally()) {
                return true;
            }
            return result.isDone() && expiresAt != null && !now.isBefore(expiresAt);
        }
    }

    public static void main(String[] args) throws Exception {
        verifiesFirstExecutionAndReplay();
        verifiesFingerprintConflict();
        verifiesConcurrentDuplicates();
        verifiesExpiry();
        verifiesInvalidArguments();
        verifiesFailedOperationCanBeRetried();
        System.out.println("IdempotencyKeyStore: all checks passed");
    }

    private static void verifiesFirstExecutionAndReplay() throws Exception {
        IdempotencyKeyStore store = new IdempotencyKeyStore(
                Duration.ofMinutes(5), Clock.systemUTC());
        AtomicInteger executions = new AtomicInteger();

        String first = store.execute("payment-1", "sha256:request-a", () -> {
            executions.incrementAndGet();
            return "approved";
        });
        String replay = store.execute("payment-1", "sha256:request-a", () -> {
            executions.incrementAndGet();
            return "unexpected";
        });

        check("approved".equals(first), "first caller should receive operation result");
        check("approved".equals(replay), "retry should replay the original result");
        check(executions.get() == 1, "replay must not execute the operation again");
        System.out.println("PASS first execution and stored-result replay");
    }

    private static void verifiesFingerprintConflict() throws Exception {
        IdempotencyKeyStore store = new IdempotencyKeyStore(
                Duration.ofMinutes(5), Clock.systemUTC());
        store.execute("payment-2", "request-a", () -> "approved");

        try {
            store.execute("payment-2", "request-b", () -> "must-not-run");
            throw new AssertionError("different fingerprint should be rejected");
        } catch (IdempotencyConflictException expected) {
            check(expected.getMessage().contains("different request fingerprint"),
                    "conflict message should explain the reason");
        }
        System.out.println("PASS fingerprint conflict rejected");
    }

    private static void verifiesConcurrentDuplicates() throws Exception {
        IdempotencyKeyStore store = new IdempotencyKeyStore(
                Duration.ofMinutes(5), Clock.systemUTC());
        int callerCount = 8;
        AtomicInteger executions = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(callerCount);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch operationStarted = new CountDownLatch(1);
        CountDownLatch releaseOperation = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(callerCount);

        try {
            @SuppressWarnings("unchecked")
            Future<String>[] callers = new Future[callerCount];
            for (int i = 0; i < callerCount; i++) {
                callers[i] = executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return store.execute("payment-concurrent", "same-request", () -> {
                        executions.incrementAndGet();
                        operationStarted.countDown();
                        if (!releaseOperation.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("test operation timed out");
                        }
                        return "shared-result";
                    });
                });
            }

            check(ready.await(5, TimeUnit.SECONDS), "callers did not become ready");
            start.countDown();
            check(operationStarted.await(5, TimeUnit.SECONDS),
                    "no caller started the operation");
            releaseOperation.countDown();

            for (Future<String> caller : callers) {
                check("shared-result".equals(caller.get(5, TimeUnit.SECONDS)),
                        "all duplicate callers should receive the same result");
            }
            check(executions.get() == 1,
                    "concurrent duplicates must execute the operation exactly once");
        } finally {
            releaseOperation.countDown();
            executor.shutdownNow();
        }
        System.out.println("PASS concurrent duplicates execute once and share result");
    }

    private static void verifiesExpiry() throws Exception {
        FakeClock clock = new FakeClock(Instant.parse("2026-01-01T00:00:00Z"));
        IdempotencyKeyStore store = new IdempotencyKeyStore(Duration.ofSeconds(10), clock);
        AtomicInteger executions = new AtomicInteger();

        String first = store.execute("payment-expiry", "same-request", () -> {
            executions.incrementAndGet();
            return "first-result";
        });
        clock.advance(Duration.ofSeconds(11));
        String afterExpiry = store.execute("payment-expiry", "same-request", () -> {
            executions.incrementAndGet();
            return "second-result";
        });

        check("first-result".equals(first), "first result should be returned");
        check("second-result".equals(afterExpiry), "expired key should execute again");
        check(executions.get() == 2, "expired entry should permit a second execution");
        System.out.println("PASS completed entry expires and permits re-execution");
    }

    private static void verifiesInvalidArguments() throws Exception {
        IdempotencyKeyStore store = new IdempotencyKeyStore(
                Duration.ofMinutes(1), Clock.systemUTC());
        expectIllegalArgument(() -> store.execute(null, "fingerprint", () -> "x"));
        expectIllegalArgument(() -> store.execute(" ", "fingerprint", () -> "x"));
        expectIllegalArgument(() -> store.execute("key", null, () -> "x"));
        expectIllegalArgument(() -> store.execute("key", " ", () -> "x"));
        expectNullPointer(() -> store.execute("key", "fingerprint", null));
        expectIllegalArgument(() -> new IdempotencyKeyStore(Duration.ZERO, Clock.systemUTC()));
        expectIllegalArgument(() -> new IdempotencyKeyStore(Duration.ofSeconds(-1), Clock.systemUTC()));
        expectNullPointer(() -> new IdempotencyKeyStore(null, Clock.systemUTC()));
        expectNullPointer(() -> new IdempotencyKeyStore(Duration.ofSeconds(1), null));
        System.out.println("PASS invalid arguments and constructor values rejected");
    }

    private static void verifiesFailedOperationCanBeRetried() throws Exception {
        IdempotencyKeyStore store = new IdempotencyKeyStore(
                Duration.ofMinutes(1), Clock.systemUTC());
        AtomicInteger executions = new AtomicInteger();

        try {
            store.execute("payment-failure", "same-request", () -> {
                executions.incrementAndGet();
                throw new IllegalStateException("temporary failure");
            });
            throw new AssertionError("operation failure should propagate");
        } catch (IllegalStateException expected) {
            check("temporary failure".equals(expected.getMessage()),
                    "original operation failure should propagate");
        }

        String retry = store.execute("payment-failure", "same-request", () -> {
            executions.incrementAndGet();
            return "recovered";
        });
        check("recovered".equals(retry), "retry should run after failed claim is released");
        check(executions.get() == 2, "failed operation should not be replayed as success");
        System.out.println("PASS failed operation releases claim for a later retry");
    }

    private static void expectIllegalArgument(CheckedAction action) throws Exception {
        try {
            action.run();
            throw new AssertionError("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void expectNullPointer(CheckedAction action) throws Exception {
        try {
            action.run();
            throw new AssertionError("expected NullPointerException");
        } catch (NullPointerException expected) {
            // Expected.
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    @FunctionalInterface
    private interface CheckedAction {
        void run() throws Exception;
    }

    private static final class FakeClock extends Clock {
        private Instant current;

        private FakeClock(Instant current) {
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
