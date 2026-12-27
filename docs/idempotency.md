# Idempotency for retried requests

Idempotency makes a repeated request represent one logical operation rather
than several side effects. It is especially important for payments, orders,
account changes, and other endpoints where a client may not know whether the
first attempt succeeded.

## Why retries and double-submits happen

A client can time out after the server has committed a change but before the
response reaches the client. A load balancer may retry a connection, a user
may submit a form twice, or a mobile app may retry after reconnecting. From the
client's perspective, the outcome is uncertain. Sending the same business
request again without protection can create a duplicate charge or order.

An idempotency key gives the server a way to recognise that a retry belongs to
an operation it has already accepted.

## Designing an idempotency key

Have the client generate a high-entropy key, commonly a UUID, once for a
logical action. The client must reuse that same key for every retry of that
action and generate a new key for a genuinely new action.

Scope keys deliberately. A practical uniqueness scope is the authenticated
user or account plus the endpoint or operation name plus the key. This avoids
unrelated callers colliding and prevents one user's key from replaying another
user's result. Derive the user/account scope from authenticated server-side
identity, not from an untrusted request field.

Require a non-blank key and impose a sensible maximum length. Treat keys as
opaque identifiers; do not encode payment details, personal data, or secrets
inside them.

## Store a request fingerprint and the response

Persist more than the key. Store at least:

- the key's scope (for example, account and operation);
- a fingerprint of the canonical request payload and relevant parameters;
- an in-progress/completed state;
- the response needed to replay the original outcome; and
- creation and expiry timestamps.

The fingerprint prevents accidental or malicious reuse of one key for a
different request. Canonicalise the request consistently before hashing it:
include fields that change the business operation, and exclude volatile
transport metadata such as trace IDs. Do not store a raw sensitive payload
when a hash or a carefully selected subset is sufficient.

On the first request, atomically reserve the scoped key and fingerprint,
perform the business operation, then store the completed response. A matching
retry must not repeat the side effect; return the stored status and response
(or a stable representation of the original result).

If the same scoped key arrives with a different fingerprint, reject it as a
conflict. Do not silently treat it as a new operation.

## Handling an in-progress request

A duplicate can arrive while the first request is still executing. Choose and
document one API behaviour:

- **Return a conflict/in-progress response:** HTTP 409 is a common choice.
  Include a stable error code so the client knows it may retry with the same
  key. Do not suggest a new key for the same logical operation.
- **Wait for the original result:** hold the duplicate until the first request
  completes, then replay the result. Bound the wait and define what happens on
  timeout or interruption.

A system may instead return an accepted/in-progress response with a status
resource. Whichever approach is chosen, never start a second side effect for
the same active key and fingerprint.

## TTL and retention

Choose the TTL from the real retry window, not an arbitrary short default.
Consider client retry policies, network delays, asynchronous processing,
provider reconciliation windows, and the business consequences of a late
duplicate. Retain keys long enough to cover the period in which a retry could
cause harm.

Expiry is a correctness decision: once an entry expires, the same key may be
accepted as a new operation. For high-value operations, keep a durable
business-level uniqueness constraint even if the idempotency response record
has a finite TTL. Define cleanup and storage limits, and avoid expiring an
in-progress record merely because its normal completion TTL elapsed.

## Database unique-constraint pattern

A relational database can coordinate requests across application instances.
Create an idempotency table with a unique constraint over the chosen scope,
for example `(account_id, operation, idempotency_key)`. Insert the key and
fingerprint as the reservation step. The unique constraint arbitrates
concurrent inserts; application-level check-then-insert logic alone is not
safe.

Within a transaction, write the business change and the completed response
record together when both live in the same database. A duplicate insert should
load the existing row, compare fingerprints, and either report in-progress or
replay the completed response. Keep transaction boundaries explicit: do not
mark an operation complete before its business effect is durable.

For work spanning multiple systems, a single database transaction cannot make
all side effects atomic. Use an outbox/inbox, durable workflow state, or
reconciliation process appropriate to the integration.

## Payment-provider idempotency

When calling a payment provider, pass a stable provider-supported idempotency
key for the logical charge or payment intent. Persist the relationship between
your internal operation and the provider key, and reuse it on retries. Read
the provider's documentation for key scope, retention, parameter-mismatch
behaviour, and which response details are replayed; these rules differ by
provider.

Provider-side idempotency protects the provider operation, but it does not
automatically make your own database updates, notifications, or fulfilment
steps idempotent. Protect each boundary and reconcile uncertain outcomes
before creating a new payment attempt.

## Failure cases and recovery

A difficult failure is a process crash after a charge succeeds but before your
service stores the provider response. A retry may arrive with no local
completed result. Do not assume the charge failed and issue a new charge with
a new key. Reuse the same provider key and query/reconcile the provider's
authoritative operation state. Persist enough identifiers to find the original
attempt, and make downstream updates safe to repeat.

Also plan for a crash after reserving a key but before starting work, a timeout
while the provider is processing, a lost response after commit, and a worker
that dies while a request is marked in progress. In-progress reservations need
a deliberate lease/recovery policy for durable systems; blindly deleting them
can allow duplicate side effects. Make state transitions observable and alert
on records stuck beyond their expected processing window.

The dependency-free, single-process teaching implementation is
[`IdempotencyKeyStore.java`](../examples/src/main/java/dev/jitain/examples/IdempotencyKeyStore.java).
It demonstrates atomic in-memory claims, fingerprint conflicts, waiting
duplicates, successful-result replay, expiry, and releasing a claim after an
operation failure. It is not a substitute for a shared durable store.

## What not to do

- Do not generate a new key for every retry; that defeats deduplication.
- Do not trust a client-supplied account scope or use a key globally without
  considering tenant/user isolation.
- Do not accept the same key with a different request fingerprint.
- Do not implement reservation as a non-atomic read followed by a write.
- Do not expire in-progress work on the same timer as completed results.
- Do not store a success response before the business operation is durable.
- Do not assume an in-memory map works across instances or survives a restart.
- Do not log raw keys, payment data, or sensitive request bodies.
- Do not assume provider idempotency protects your own database and downstream
  side effects.
