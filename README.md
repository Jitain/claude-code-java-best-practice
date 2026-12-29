# Claude Code Java Best Practice

Practical, opinionated guidance for Java developers who use AI coding tools
(Claude Code and similar assistants) on real production services — without
letting generated code quietly lower the bar.

This repository collects the working rules, review checklists, project
templates, and small compilable examples that help a Java team get the speed
of an AI assistant while keeping the correctness, security, and operability
standards a production system needs.

## Who this is for

- Java backend developers (Java 17+, Spring Boot, Kafka, relational and
  document stores) who pair with an AI coding assistant day to day.
- Tech leads and reviewers who need a shared, written standard for what
  "good" AI-assisted code looks like in a pull request.
- Teams adopting AI tools in regulated or data-sensitive domains, where a
  wrong answer is a compliance problem, not just a bug.

## What's inside

| Area | Document |
| --- | --- |
| Threads, executors, and safe concurrency | [docs/concurrency.md](docs/concurrency.md) |
| Spring Boot service structure and configuration | [docs/spring-boot.md](docs/spring-boot.md) |
| Kafka producers, consumers, and exactly-once-ish processing | [docs/kafka.md](docs/kafka.md) |
| Testing strategy for AI-assisted changes | [docs/testing.md](docs/testing.md) |
| Reviewing AI-generated code like a senior engineer | [docs/code-review-with-ai.md](docs/code-review-with-ai.md) |
| Security, secrets, and personal-data handling | [docs/security-and-data.md](docs/security-and-data.md) |
| Rate-limiting algorithms and distributed deployment | [docs/rate-limiting.md](docs/rate-limiting.md) |
| Idempotency keys, request fingerprints, and safe retries | [docs/idempotency.md](docs/idempotency.md) |
| Circuit breakers for failing dependencies | [docs/circuit-breaker.md](docs/circuit-breaker.md) |

Templates you can copy into your own project:

- [templates/CLAUDE.md](templates/CLAUDE.md) — a project-instructions file
  that tells an AI assistant your stack, build commands, conventions, and
  hard rules before it writes a line of code.
- [templates/pull-request-checklist.md](templates/pull-request-checklist.md)
  — a PR checklist tuned for AI-assisted changes.

Runnable examples (plain Java 17, no external dependencies):

- `examples/` — [idempotency key store](examples/src/main/java/dev/jitain/examples/IdempotencyKeyStore.java),
  bounded executors, retry with backoff and jitter, validated value objects,
  token-bucket rate limiting, and circuit breaking. Each example has a `main` method with
  self-checks so you can compile and run it directly.

## Core principles

1. **The assistant proposes, the tests dispose.** No generated change merges
   without tests that would fail if the change were wrong.
2. **Context before code.** A short, accurate `CLAUDE.md` (stack, commands,
   conventions, forbidden patterns) prevents most bad generations.
3. **Small diffs, reviewed like human diffs.** AI authorship is not a review
   exemption; if anything, fluent-but-wrong code needs sharper review.
4. **Never invent facts.** APIs, configuration keys, library behaviour, and
   metrics must be verified against docs or code, not recalled confidently.
5. **Operability is part of correctness.** Logging, metrics, timeouts,
   retries, and idempotency are designed in, not bolted on.

## Quick start

```sh
# Compile and run an example (Java 17+)
cd examples
javac -d out $(find src -name '*.java')
java -cp out dev.jitain.examples.IdempotencyKeyStore
```

Copy `templates/CLAUDE.md` into your repository root, fill in the bracketed
sections, and point your AI assistant at it.

## Contributing

Contributions are welcome — corrections, new checklists, and small examples
especially. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first. In short:
keep examples dependency-free and compilable, cite sources for factual
claims, and never include proprietary code, credentials, or personal data.

## License

MIT — see [LICENSE](LICENSE).

## Maintainer

Maintained by Jitain Arora, a London-based backend engineer and product lead
working on automated income verification for UK lenders (Java, Spring Boot,
Kafka, Azure, Kubernetes).
