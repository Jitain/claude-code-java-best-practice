# Concurrency Best Practices

AI assistants write plausible-looking concurrent code that fails under load:
unbounded queues, swallowed interrupts, shared mutable state. These rules
catch most of it in review.

## Rules

1. **Never create threads directly in request paths.** Use an `ExecutorService`
   with a bounded queue and a named thread factory, sized from measured load —
   not `Executors.newCachedThreadPool()` in production services.
2. **Bound everything.** Queues, retries, connection pools, and caches all get
   explicit limits plus a defined behaviour when the limit is hit (reject,
   shed, or back-pressure — never "grow forever").
3. **Prefer immutability.** Records and `final` fields remove whole classes of
   race conditions. Share immutable snapshots, not mutable objects.
4. **Guard shared state with one obvious mechanism.** Either a lock, an atomic,
   or confinement to one thread. If a reviewer has to guess, it is wrong.
5. **Respect interruption.** Catching `InterruptedException` means restoring
   the flag (`Thread.currentThread().interrupt()`) and stopping work — never
   logging and continuing the loop.
6. **Set timeouts on every blocking call.** `Future.get()`, HTTP clients,
   database calls, and lock acquisition (`tryLock` with a timeout where
   contention is possible).
7. **Avoid `synchronized` on public methods and on `this`.** Use a private
   lock object so callers cannot interfere with your locking.
8. **Virtual threads (Java 21+) are not free concurrency.** They help with
   blocking I/O; they do not fix unbounded downstream calls. Still bound
   concurrency toward databases and third-party APIs with semaphores.
9. **Test concurrency deliberately.** Latches to force interleavings, stress
   loops in CI, and assertions on invariants — not `Thread.sleep` and hope.

## Review prompts for AI-generated concurrent code

- Where is the bound, and what happens when it is reached?
- Who owns this executor's lifecycle, and is it shut down cleanly?
- What shared state exists, and what exactly guards it?
- What happens on interrupt, timeout, and partial failure?

See `examples/` for a bounded-executor example with rejection handling.
