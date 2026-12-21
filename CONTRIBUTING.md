# Contributing

Thanks for helping improve this guide. The bar is simple: everything here
should be something a working Java team could adopt tomorrow.

## What makes a good contribution

- **Corrections** — wrong API details, outdated guidance, broken examples.
  These are the most valuable contributions of all.
- **Checklists and rules** that come from real production experience, with a
  one-line "why" for each rule.
- **Small examples** that compile with plain `javac` on Java 17+ and carry a
  `main`-method self-check. No external dependencies in `examples/`.
- **Template improvements** that make `templates/CLAUDE.md` easier to adopt.

## Ground rules

1. Original content only. Do not paste proprietary code, internal documents,
   credentials, tokens, or personal data — yours or anyone else's.
2. Factual claims about libraries or platforms should link to official
   documentation. "The AI said so" is not a source; verify before you write.
3. Keep the tone direct and practical. Prefer "do X, because Y" over essays.
4. One topic per pull request, with a short description of what changed and
   why.

## Workflow

1. Fork the repository and create a branch.
2. Make your change. If you touch an example, compile and run it:

   ```sh
   cd examples
   javac -d out $(find src -name '*.java')
   java -cp out dev.jitain.examples.<ExampleClass>
   ```

3. Open a pull request using the checklist in
   `templates/pull-request-checklist.md`.
4. Expect review comments; they are about the change, not about you.

## Reporting problems

Open an issue with: what you expected, what the guide/example says, and a
link or reproduction if you have one.
