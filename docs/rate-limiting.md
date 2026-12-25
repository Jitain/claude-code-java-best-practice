# Rate limiting

Rate limiting protects a service and its dependencies from bursts, accidental
retry storms, and abusive traffic. Choose an algorithm based on the traffic
shape and the guarantees the API needs.

## Common algorithms

- **Token bucket:** tokens accumulate at a configured rate up to a capacity.
  Requests consume tokens. It permits a bounded burst while enforcing a
  long-term average rate; fractional refill avoids coarse time steps.
- **Fixed window:** count requests in fixed intervals (for example, per
  minute). It is simple and inexpensive, but traffic can nearly double the
  intended rate across a window boundary.
- **Sliding window:** count requests over the preceding interval, exactly or
  approximately. It smooths fixed-window boundaries, usually with more state
  or computation.
- **Leaky bucket:** queue or release work at a steady rate. It smooths bursts
  rather than allowing them through immediately; a bounded queue is needed
  to keep latency and memory under control.

## From one process to a fleet

An in-memory limiter is useful for a single JVM, but each application
instance has its own counters and tokens. With multiple instances, a caller
can multiply its effective allowance by spreading requests across the fleet.
Use a shared store such as Redis when a fleet-wide limit is required, and
perform read/check/update atomically (for example, with a Lua script or an
appropriate atomic primitive). Avoid assuming a separate read followed by a
write is safe under concurrency.

Shared state introduces trade-offs: a popular key can become a hot key and
concentrate load, while clocks on different machines can disagree. Prefer
server-side time or a consistent time source for refill calculations, keep
key cardinality and expiration under control, and consider partitioning or
hierarchical limits where one global key would bottleneck.

## API behaviour and key design

When a request exceeds its limit, return **HTTP 429 Too Many Requests**.
Include `Retry-After` when a useful retry time can be calculated; express it
as seconds or an HTTP date. Do not promise an exact retry time if the
algorithm or distributed state makes it approximate.

Choose the identity being limited deliberately:

- **Per user** gives authenticated users a predictable allowance, but shared
  accounts or unauthenticated routes need separate treatment.
- **Per API key** is useful for client/application quotas and plan-based
  limits; protect keys and define how key rotation affects quota state.
- **Per IP** can protect public endpoints before authentication, but NAT,
  proxies, and carrier networks can group many legitimate users together.
  Trust forwarded client IP headers only from known proxies.

Consider fairness as well as abuse prevention. A single global limit can let
one busy caller consume capacity needed by everyone else. Combine per-client
limits with a service-wide safety limit when appropriate, and document whether
limits are shared across a user's devices or API keys.

## Operations and failure policy

Emit at least allowed and rejected request counts, tagged by a bounded set of
dimensions such as route and limiter policy. Avoid raw user IDs, API keys, or
IP addresses as metric labels; their cardinality and sensitivity make them
poor metric dimensions. Track store errors and latency as well so failures are
visible.

Decide explicitly what happens when the limiter store is unavailable:

- **Fail-open** allows traffic to continue. This favours availability but can
  expose the service and downstream dependencies to overload.
- **Fail-closed** rejects or defers requests. This protects dependencies but
  makes a limiter outage an API availability incident.

The right choice depends on endpoint risk and downstream capacity. Document
the policy per route, alert on store failures, and test the degraded mode.
