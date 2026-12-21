package dev.jitain.examples;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Minimal idempotency-key store: the first caller for a key "claims" it,
 * retries with the same key are recognised as duplicates until expiry.
 *
 * In production, back this with a database unique constraint or a shared
 * store (e.g. Redis SET NX with TTL) so it works across instances. The
 * shape of the API — claim atomically, expire deliberately — is the point.
 */
public final class IdempotencyKeyStore {

    private final ConcurrentHashMap<String, Instant> claims = new ConcurrentHashMap<>();
    private final Duration ttl;
    private final Clock clock;

    public IdempotencyKeyStore(Duration ttl, Clock clock) {
        this.ttl = Objects.requireNonNull(ttl, "ttl");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("ttl must be positive");
        }
    }

    /**
     * Atomically claims {@code key}.
     *
     * @return {@code true} if this caller is the first (do the work);
     *         {@code false} if the key was already claimed (duplicate —
     *         return the original result instead of repeating effects).
     */
    public boolean claim(String key) {
        Objects.requireNonNull(key, "key");
        Instant now = clock.instant();
        Instant expiry = now.plus(ttl);
        // compute() makes check-and-set atomic per key.
        boolean[] claimed = {false};
        claims.compute(key, (k, existing) -> {
            if (existing == null || existing.isBefore(now)) {
                claimed[0] = true;
                return expiry;
            }
            return existing;
        });
        return claimed[0];
    }

    public static void main(String[] args) {
        IdempotencyKeyStore store =
                new IdempotencyKeyStore(Duration.ofHours(24), Clock.systemUTC());

        check(store.claim("payment-123"), "first claim should succeed");
        check(!store.claim("payment-123"), "duplicate claim should be rejected");
        check(store.claim("payment-124"), "different key should succeed");
        System.out.println("IdempotencyKeyStore: all checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
