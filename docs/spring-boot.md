# Spring Boot Best Practices

## Structure

- Organise by feature (`verification/`, `billing/`), not by layer alone.
  Controllers stay thin: validate input, call a service, map the result.
- Keep domain logic out of controllers and out of JPA entities. Services own
  transactions; repositories own queries.
- Constructor injection only. Field injection hides dependencies and breaks
  plain unit tests — assistants suggest it often, reject it in review.

## Configuration

- Type-safe configuration with `@ConfigurationProperties` records and
  validation (`@Validated`), not scattered `@Value` strings.
- Secrets come from the environment or a secret manager, never from
  `application.yml` in the repository. Add a CI check that fails on
  committed credentials.
- Profiles are for environment differences, not feature flags. Use a real
  flag mechanism for behaviour toggles.

## APIs

- Validate every request body (`jakarta.validation`) and return a consistent
  error shape (RFC 9457 problem details) from a single
  `@RestControllerAdvice`.
- Version deliberately (URI or header) and never change a published field's
  meaning. Additive changes only within a version.
- Idempotency keys on unsafe endpoints that clients may retry — payments,
  submissions, verification requests. See the idempotency example.
- Timeouts and circuit breakers on every outbound call; a slow dependency
  must not exhaust your thread pool.

## Data

- Migrations are code: Flyway/Liquibase, reviewed, forward-only in
  production. Never let Hibernate auto-generate production schema
  (`ddl-auto: validate` at most).
- Watch for N+1 queries in AI-generated JPA code; fetch plans and
  projections beat lazy-loading surprises.
- Optimistic locking (`@Version`) on aggregates that concurrent requests can
  update.

## Operability

- Structured logging with a correlation id propagated across services;
  never log secrets or full personal data.
- Actuator health/readiness separated: readiness fails when dependencies are
  down, liveness only when the process is wedged.
- Metrics for the business outcome (requests verified, manual-review rate),
  not just JVM graphs.
