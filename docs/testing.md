# Testing Best Practices for AI-Assisted Changes

Generated code and generated tests can share the same misunderstanding.
Testing discipline is what breaks that symmetry.

## Rules

1. **Write or specify the test before accepting the implementation.** Even a
   bullet list of cases ("empty input, duplicate submission, downstream
   timeout") forces the assistant to handle them.
2. **Tests assert behaviour, not implementation.** If a refactor breaks the
   test but not the behaviour, the test was wrong.
3. **Cover the unhappy paths explicitly:** validation failures, duplicates
   and retries, timeouts, partial failures, boundary values. Assistants
   default to the happy path; reviewers must not.
4. **No mocking what you own.** Mock at system boundaries (HTTP, queues,
   clocks); use real objects for your own domain logic.
5. **Integration tests for wiring:** Spring context, database migrations,
   Kafka offset behaviour — with Testcontainers where feasible.
6. **Deterministic tests only.** Inject clocks and randomness; no sleeps, no
   dependence on test order or wall time.
7. **Mutation-check important logic.** If flipping a condition would not fail
   a test, the test suite is decoration.
8. **Name tests as specifications:** `rejectsDuplicateSubmissionWithSameIdempotencyKey`
   beats `testSubmit2`.

## Reviewing AI-written tests

- Does each test fail if the production change is reverted? (Try it.)
- Are assertions specific, or just `assertNotNull` and status 200?
- Are test data realistic — real-shaped documents, edge-case amounts,
  time zones — or toy values that hide bugs?
- Is anything mocked so heavily that the test only verifies the mock?

## Coverage

Treat coverage as a smoke alarm, not a target. High coverage of trivial code
with no assertions on money, state transitions, or error paths is worse than
honest partial coverage of the risky parts.
