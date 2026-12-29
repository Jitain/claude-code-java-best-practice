# Examples

Small, dependency-free Java 17 examples. Each class has a `main` method
with self-checks that throw `AssertionError` if behaviour is wrong.

```sh
javac -d out $(find src -name '*.java')
java -cp out dev.jitain.examples.IdempotencyKeyStore
java -cp out dev.jitain.examples.BoundedExecutorExample
java -cp out dev.jitain.examples.RetryWithBackoff
java -cp out dev.jitain.examples.Money
java -cp out dev.jitain.examples.TokenBucketRateLimiter
javac -d out src/main/java/dev/jitain/examples/CircuitBreaker.java && java -cp out dev.jitain.examples.CircuitBreaker
```

| Example | Pattern |
| --- | --- |
| `IdempotencyKeyStore` | Thread-safe claim/complete store with fingerprint conflicts, in-progress duplicate handling, result replay, and TTL; see [the idempotency guide](../docs/idempotency.md) |
| `BoundedExecutorExample` | Bounded thread pool + queue with explicit rejection |
| `RetryWithBackoff` | Bounded retries, exponential backoff, jitter, deadline |
| `Money` | Validated value object; `BigDecimal`, explicit rounding |
| `TokenBucketRateLimiter` | Token-bucket rate limiting with burst + steady refill |
| [`CircuitBreaker`](src/main/java/dev/jitain/examples/CircuitBreaker.java) | Thread-safe CLOSED/OPEN/HALF_OPEN dependency protection; see [the circuit-breaker guide](../docs/circuit-breaker.md) |
