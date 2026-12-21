# Code Review With AI Assistants

AI-generated code is fluent, confident, and occasionally wrong in ways that
read beautifully. Review it harder than human code, not softer.

## Before generation

- Give the assistant context first: a `CLAUDE.md` with stack, commands,
  conventions, and forbidden patterns (see `templates/CLAUDE.md`).
- Ask for a plan on non-trivial changes, and correct the plan before code
  exists. Fixing a plan is cheaper than fixing a diff.
- Specify the unhappy paths yourself: duplicates, retries, timeouts,
  validation, partial failure. Assistants optimise for the happy path.

## During review

1. **Verify every factual claim.** API signatures, config keys, library
   behaviour, default values — check against docs or source. Hallucinated
   methods compile in the assistant's head only.
2. **Read the diff, not the summary.** The assistant's description of its
   change is marketing; the diff is the truth.
3. **Check the edges:** nulls, empty collections, boundary values, time
   zones, currency rounding, concurrent access, resource closing.
4. **Check what is missing:** timeouts, retries with backoff, idempotency,
   logging without secrets, metrics, migration scripts, tests for failure
   paths.
5. **Watch for silent scope creep:** refactors, dependency upgrades, and
   formatting churn mixed into a feature diff. Split them.
6. **Dependencies are liabilities.** Every new library needs a reason, a
   licence check, and a maintenance signal. Prefer the standard library.

## Authorship and accountability

- The human who merges owns the code. "The AI wrote it" is never an incident
  explanation.
- Disclose AI assistance where your team or client policy requires it.
- Never paste proprietary code, customer data, or credentials into tools
  your organisation has not approved for that data.

## A short pre-merge checklist

- [ ] Tests fail without the change and pass with it
- [ ] Unhappy paths covered (duplicate, timeout, invalid input)
- [ ] No secrets, personal data, or proprietary code in code, logs, or tests
- [ ] Timeouts/retries/idempotency where calls cross a network
- [ ] Migration and rollback considered for schema changes
- [ ] Observability: log line and metric for the new behaviour
