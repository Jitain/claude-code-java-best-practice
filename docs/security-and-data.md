# Security and Data Handling

## Secrets

- Secrets live in a secret manager or environment, never in the repository,
  never in logs, never in test fixtures. Rotate anything that was ever
  committed — deleting the line is not enough, git history remembers.
- Least privilege for service accounts and API keys; separate credentials per
  environment.

## Input and output

- Validate and constrain every external input (types, ranges, lengths);
  reject, don't sanitise-and-hope.
- Parameterised queries only. String-built SQL/JPQL is an automatic review
  rejection, whoever or whatever wrote it.
- Encode output for its context (HTML, JSON, logs) to prevent injection and
  log forging.

## Personal and regulated data

- Collect the minimum, retain it for a defined period, and know how to
  delete it on request.
- Never log full personal data, document contents, or credentials. Log ids
  and outcomes; keep payloads in access-controlled stores.
- Encrypt in transit (TLS everywhere) and at rest; manage keys separately
  from the data.
- Audit trail for decisions that affect people: who/what decided, on what
  inputs, with which rule or model version. In regulated domains this is a
  product feature, not paperwork.

## Dependencies

- Pin versions, scan for known vulnerabilities in CI, and update on a
  schedule rather than in a panic.
- Prefer boring, maintained libraries. An AI suggestion of an obscure
  package is a supply-chain decision — review it like one.

## AI-tool hygiene

- Only use AI tools approved by your organisation for the data involved.
- Strip secrets and customer data from prompts, examples, and bug reports.
- Treat generated security-sensitive code (auth, crypto, token handling) as
  guilty until reviewed by someone who understands the threat model. Prefer
  platform/framework primitives over hand-rolled crypto — always.
