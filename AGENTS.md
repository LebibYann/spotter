# Agent instructions

This file says how to work in spotter. Project facts go in `docs/`.

## Orientation

Read the document that matches the moment. Do not guess from this file.

| When | Read |
|---|---|
| Taking an issue, coordinating agents or reviewing a pull request | `CONTRIBUTING.md` |
| Starting work, or tempted by a later milestone | `docs/ROADMAP.md` |
| Asking what was decided, why, or what is still open | `docs/DECISIONS.md` |
| Touching a business rule or its test | `docs/RULES.md` |
| Adding a module, a call across modules, or an endpoint | `docs/ARCHITECTURE.md` |
| Naming a thing in code, interface copy, or a commit | `docs/GLOSSARY.md` |
| Writing code or a test, branching, or committing | `docs/CONVENTIONS.md` |

## Judgment calls

- A decision in `docs/DECISIONS.md` is settled. Reopen it only with new evidence: a failed prototype, a changed framework version, or a source read in full.
- One milestone at a time. File an issue for anything that belongs to a later one.
- Where a decision is marked "by trial", prototype it at its milestone and recommend from what you observed.
- When a doc and the running code disagree, believe the code, and fix the doc in the same pull request.

## Working together

- The project owner is `@LebibYann`. Route product decisions through the issue.
- Work within the assigned issue. Check for overlapping work before editing. Use a separate worktree for each concurrent writer.
- Keep decisions and handoffs in the repository or issue. Report what you verified and what remains. Never claim a human review.
- Merge a pull request only when its author explicitly asks.

## Needs the project owner

- The entries under "Left to the user" in `docs/DECISIONS.md`. Ask. Do not decide them.
- Adding a dependency. Say why first.
- Changing a boundary in `docs/ARCHITECTURE.md`. Write the decision entry first.

## Never

- Never commit a secret, a token, or real athlete data. Fixtures are invented.
- Never change a committed Flyway migration.
- Never let a module touch another module's internal classes. Spring Modulith fails the build.
- Never answer 403 for a resource that belongs to another coach. Answer 404 (rule R1).
- Never weaken a test to make it pass.
- Never publish a performance or coverage number that was not measured.

## Before pushing

Run `scripts/check.sh`. It is what CI runs. After you push, read the result of the `check` job.
