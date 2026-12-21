# Project instructions for AI coding assistants

<!--
Copy this file to your repository root as CLAUDE.md and replace every
[bracketed] section. Keep it short and current: stale instructions are
worse than none. Review it whenever the stack or conventions change.
-->

## Project

[One paragraph: what this service does, who uses it, and the one failure
mode that matters most. Example: "Income verification API for UK lenders.
A wrong accept is a compliance incident; a wrong reject costs manual
review. Correctness beats latency."]

## Stack

- Java [17/21], Spring Boot [3.x], build tool [Maven/Gradle]
- Data: [PostgreSQL / MongoDB / Redis], messaging: [Kafka]
- Cloud: [Azure/AWS/GCP], containers: Docker + Kubernetes

## Commands

- Build: `[./mvnw verify]`
- Unit tests: `[./mvnw test]`
- Integration tests: `[./mvnw verify -Pintegration]`
- Run locally: `[./mvnw spring-boot:run]`
- Format/lint: `[command]`

Always run the relevant tests before declaring a change done, and paste
failures verbatim rather than summarising them away.

## Conventions

- Constructor injection only; no field injection.
- Records for DTOs and value objects; validate in compact constructors.
- Package by feature; controllers thin, services own transactions.
- Errors: RFC 9457 problem details from one `@RestControllerAdvice`.
- Logging: structured, correlation id on every line, no secrets or
  personal data in logs.
- Time: inject `Clock`; never call `Instant.now()` in domain logic.
- Money: `BigDecimal` with explicit scale/rounding; never `double`.

## Hard rules (never violate, even if asked casually)

- No secrets, credentials, or customer data in code, tests, or commits.
- No string-built SQL/JPQL; parameterised queries only.
- No new dependency without stating why, its licence, and alternatives.
- No schema change without a migration script and a rollback note.
- Unsafe endpoints that clients may retry require idempotency keys.
- Every outbound call has a timeout; retries use backoff with jitter and
  a bounded attempt count.

## Working style

- For non-trivial changes, propose a short plan first and wait for
  confirmation.
- Small, single-purpose diffs. No drive-by refactors or formatting churn.
- Specify unhappy paths (duplicate, timeout, invalid input, partial
  failure) in tests before implementation.
- If a library/API detail is uncertain, say so and check the docs —
  never invent a method, config key, or default value.
- Match the surrounding code's naming and style over generic best
  practice.
