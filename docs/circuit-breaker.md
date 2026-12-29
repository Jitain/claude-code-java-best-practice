# Circuit breakers

A circuit breaker protects a caller when a downstream dependency is failing or
responding too slowly. Without one, requests can continue piling onto an
unhealthy service: application threads wait, connection pools fill, queues
grow, and otherwise healthy parts of the system can fail in a cascade.

A breaker does not make a dependency healthy. It limits repeated calls while
the dependency recovers and gives the caller a defined place to handle
rejection.

## The three states

| State | Behaviour | Transition |
| --- | --- | --- |
| **CLOSED** | Calls are allowed and failures are observed. | Open when the configured failure condition is reached. |
| **OPEN** | Calls fail fast; the dependency is not invoked. | Move to half-open after the open wait duration. |
| **HALF_OPEN** | Allow a limited number of probe calls. | Close if the permitted probes succeed; reopen on a probe failure. |

The open wait is a recovery pause, not proof that the dependency has recovered.
Half-open probes test whether normal traffic can safely resume. Limit their
number so a recovering service is not immediately flooded.

## Choosing the opening threshold

Two common approaches are:

- **Consecutive failures:** open after a configured number of failures in a
  row. A successful call resets the count. This is simple and works well when
  traffic is steady, but a low-volume dependency may take a long time to reach
  the threshold.
- **Failure rate over a sample window:** open when the proportion of failures
  exceeds a threshold, usually after a minimum number of calls. This adapts
  better to varying traffic, but requires a rolling time or count window and
  careful treatment of low sample sizes.

Some libraries also support slow-call detection: open when too many calls
exceed a configured duration, even if they eventually succeed. This can catch
a dependency that is technically responding but tying up caller resources.
Choose thresholds from service behaviour and latency objectives; do not copy
arbitrary defaults without understanding their effect.

## Decide what counts as a failure

The breaker should represent dependency health, not every unsuccessful
business response. Dependency timeouts, connection failures, and relevant 5xx
responses usually count. Client-caused 4xx responses usually should not:
a malformed request or an authorization denial does not mean the dependency
is unhealthy.

Classify exceptions and response statuses deliberately. Some errors may need
to be ignored, while a small number of domain-specific responses may indicate
a dependency problem. Keep this policy close to the dependency integration
and test it. A breaker that counts every exception can open because of
application bugs or invalid client input; one that ignores real transport
failures provides little protection.

## Half-open probing

After the open duration elapses, move to HALF_OPEN and permit only a small,
bounded number of probes. If all permitted probes succeed, close the breaker
and reset its failure history. If any probe fails, reopen immediately and
restart the open timer.

Do not allow unlimited concurrent probes. Calls beyond the probe allowance
should fail fast rather than queue behind the dependency. Define what happens
to probe calls already in flight when another probe fails; late successes
must not close a breaker that has already reopened.

## Fallbacks and rejected calls

When the breaker rejects a call, the caller can return a fallback or surface
an error. The fallback must preserve business correctness:

- A cached or stale value can be suitable for read-only information when its
  age and limitations are clear.
- A safe default can work for optional, non-critical enrichment, provided
  downstream logic does not mistake it for verified data.
- An explicit unavailable response is often safer than fabricating a result.

Fallbacks can be dangerous for payments, account changes, identity decisions,
or other operations where a default could create an incorrect side effect or
misrepresent an authoritative outcome. Do not silently approve, decline, or
repeat a financial operation just because a dependency is unavailable.
Prefer an explicit failure or a durable workflow that can reconcile the
outcome later.

## Retries, timeouts, and bulkheads

A circuit breaker is not a substitute for a timeout. Without a bounded
timeout, an in-flight call can occupy a thread or connection indefinitely
even after the breaker opens. Set connection and response timeouts appropriate
to the dependency and the caller's end-to-end deadline.

Use bulkheads to cap concurrent work per dependency, such as a dedicated
connection pool, semaphore, or bounded executor. This prevents one slow
dependency from consuming all caller resources. Timeouts bound individual
waits; bulkheads bound concurrency; breakers stop repeated attempts during
sustained failure. They solve related but different problems.

Retries can help with brief transient faults, but retrying every failure can
amplify an outage. Keep retry counts small, use backoff and jitter, and honour
the remaining request deadline. A common arrangement is to put a bounded
retry policy inside the breaker so the breaker observes the final outcome of
one logical call. If retries are outside the breaker, each attempt may be
counted separately and can trip it faster. Either arrangement can be valid,
but make the semantics explicit and avoid nested retry policies that multiply
attempts into a retry storm.

## Scope breakers per dependency

Use separate breakers for independently failing dependencies or meaningful
dependency operations. One global breaker can let an outage in one service
block unrelated calls. Conversely, creating a breaker for every user or
unbounded request key can create excessive state. Choose a stable, bounded
scope such as a downstream service and operation, and isolate pools and
timeouts consistently with that scope.

## Metrics and alerts

Expose enough information to understand both protection and dependency
health. Useful signals include:

- current breaker state and state-transition counts, with dependency and
  operation dimensions;
- calls permitted, rejected while OPEN, and rejected because half-open probe
  capacity is exhausted;
- successful calls, counted failures, and slow calls;
- call latency and timeout counts; and
- time spent OPEN or HALF_OPEN, plus probe outcomes.

Use bounded labels. Avoid raw customer identifiers, request IDs, or other
high-cardinality or sensitive values as metric dimensions. Alert on sustained
open state, repeated open/close transitions, rising rejection rates, and
dependency latency or failure changes. A state transition is useful context,
not a complete diagnosis: correlate it with dependency and caller signals.

## Testing

Inject a clock so tests can advance time without sleeping. Verify normal
pass-through, failure counting and reset-on-success, transition to OPEN at
the threshold, fail-fast rejection without invoking the action, transition
to HALF_OPEN after the wait, successful probes closing the breaker, and a
failed probe reopening it. Also test invalid configuration and concurrent
probe limits. For concurrency tests, coordinate calls with latches rather
than relying on timing sleeps.

The dependency-free Java 17 teaching implementation is
[`CircuitBreaker.java`](../examples/src/main/java/dev/jitain/examples/CircuitBreaker.java).
It demonstrates consecutive-failure counting and bounded half-open probes in
one process. It is not a replacement for a maintained production library.

## Common mistakes

- Counting client 4xx responses or unrelated application exceptions as
  dependency failures.
- Treating an OPEN breaker as a replacement for timeouts on calls already
  in flight.
- Allowing too many half-open probes to hit a recovering dependency at once.
- Retrying aggressively without backoff, jitter, or an end-to-end deadline.
- Sharing one breaker across unrelated dependencies.
- Returning a fallback that silently changes the meaning of a payment or
  other business-critical operation.
- Exposing high-cardinality identifiers in breaker metrics.
- Treating an in-memory example as distributed state shared across instances.
