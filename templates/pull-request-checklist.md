# Pull request checklist (AI-assisted changes)

Copy into `.github/PULL_REQUEST_TEMPLATE.md` in your project.

## What and why

- [ ] Summary states the user-visible change and the reason for it
- [ ] Linked issue/ticket; scope is one change, no drive-by refactors

## Correctness

- [ ] Tests added/updated; they fail without this change
- [ ] Unhappy paths covered: invalid input, duplicate/retry, timeout,
      partial failure
- [ ] Concurrency considered: shared state, bounds, interruption
- [ ] Idempotency where clients or consumers may retry

## Safety

- [ ] No secrets, credentials, or personal data in code, tests, or logs
- [ ] Input validated; queries parameterised; output encoded
- [ ] New dependencies justified (why, licence, maintenance)
- [ ] Schema changes have a migration and a rollback note

## Operability

- [ ] Timeouts on outbound calls; bounded retries with backoff + jitter
- [ ] Log line and metric for the new behaviour; alerts considered
- [ ] Feature flag / staged rollout if the change is risky

## AI assistance

- [ ] AI assistance disclosed per team policy
- [ ] Every generated factual claim (API, config key, default) verified
      against docs or source
- [ ] A human reviewer has read the full diff, not just the summary
