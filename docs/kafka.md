# Kafka Best Practices

Event-driven code fails in specific, predictable ways. Most of them are
about duplicates, ordering, and poison messages — exactly the things fluent
generated code tends to skip.

## Producers

- `acks=all` with idempotence enabled for anything that matters; accept the
  small latency cost.
- Key messages by the aggregate id when per-aggregate ordering matters, and
  say so in a comment — the next engineer will not guess it.
- Publish domain events, not database rows. Include event id, type, version,
  timestamp, and correlation id in every message.
- Use the transactional outbox pattern when a database write and an event
  must agree; dual writes without it will eventually disagree.

## Consumers

- **Assume at-least-once delivery.** Every consumer is idempotent: dedupe on
  event id (unique constraint or idempotency store) before applying effects.
- Commit offsets only after the work is durably done. Auto-commit plus a
  crash equals silent data loss.
- Poison messages go to a dead-letter topic after bounded retries with
  backoff — one bad message must not stall a partition forever.
- Schema changes are additive and versioned (Avro/JSON Schema with a
  registry, compatibility checks in CI). Never repurpose a field.
- Rebalance awareness: keep processing per record fast, or use cooperative
  rebalancing and pause/resume for slow handlers.

## Testing

- Contract tests for event schemas between producer and consumers.
- Integration tests with a real broker (Testcontainers) for offset, retry,
  and DLQ behaviour; mocks hide exactly these bugs.
- Replay drills: know how you would reprocess a topic from a timestamp
  before you need to at 3 a.m.

## Review prompts

- What happens when this message arrives twice? Out of order? Malformed?
- Where is the dedupe key stored, and for how long?
- What is the consumer lag alert, and who gets paged?
