# Conventions

How code, tests and commits are written in spotter. For the layout and its boundaries, see `docs/ARCHITECTURE.md`.

## One command equals CI

Run `scripts/check.sh` before you push. CI runs the same command and nothing else. If a check exists only in CI or only on your machine, move it into `scripts/check.sh`.

## Language

Everything is in English: code, docs, commits, issues, pull requests and interface copy (D23).

## Java

- Java 25. Records for values and DTOs, `sealed` types and exhaustive `switch` for variants.
- Identifiers and units get their own type (`ProgramId`, `Kilograms`) where a mix-up is possible.
- No logic in controllers: they translate HTTP to the module and back.
- Errors leave as Problem Details (RFC 9457). No raw exception or SQL detail leaves the API.
- Comments say why: a measurement, a constraint, a rejected alternative.

## Angular

- Standalone components, signals, routes per role. A feature lives in `features/<area>/` and adds its routes to its role's routes file.
- Unit tests sit beside the code as `*.spec.ts`. Use `fakeToken` from `core/auth/test-tokens.ts` to act as a role.
- The front end holds no business rule: it shows what the API computes.

## Tests

- **A bug fix starts with a failing test in its own commit**, `test(scope): reproduce …`, then the fix, `fix(scope): …`. The test commit may be red. The fix and the head of the pull request must be green.
- **Business rules are test-first.** The test encodes the rule from `docs/RULES.md`, then the code satisfies it.
- **Never weaken a test to make it pass.**
- Assert what a user of the code can observe, not how the code does it.
- **Integration tests run on a real PostgreSQL** with Testcontainers, never H2. Annotate them `@IntegrationTest`, so every test shares one context and one container. Call the API through `Api`: `api.anonymous()` sends no token, `api.as(userId, role)` signs one for any user.
- **Business rules are unit tests without Spring.** They take a `Clock` or a time as an argument.
- **Every endpoint has an access test:** the coach next door gets a 404.
- **A gate that has never been seen to fail is not a gate.** `scripts/check.sh` proves that the commit lint rejects planted messages.
- **Never change a committed migration.** Add a new one, named `V<yyyyMMddHHmm>__<what_it_does>.sql` (D26).

## Dependencies

- Adding a dependency is a design decision. Say why in the pull request.
- GitHub Actions are pinned by SHA, with the version in a comment.

## Commits

Conventional Commits, checked by the `commit-msg` hook and by `scripts/check.sh`:

```
type(scope): subject in lowercase, imperative, at most 72 characters

The body says why, wrapped at 72 columns.
```

- Types: `feat fix test docs refactor perf style build ci chore`.
- Scopes, optional: `api`, `web`, `db`, `infra`, `scripts`, `deps`, `deps-dev` (Dependabot uses it for development dependencies).
- One logical change per commit. Keep a move and an edit in separate commits.
- Run `scripts/setup.sh` once per clone to turn on the hook.

## Branches and pull requests

- One worktree per agent or developer working at the same time. Run tests, not `docker compose up`, in parallel worktrees: two stacks collide on their ports.
- `main` is the only long-lived branch. Branch from it as `type/slug`, for example `feat/program-versions`.
- Update a branch by a rebase onto `origin/main`. Never merge `main` into it. The commit lint rejects merge commits.
- The pull request title follows the commit format. The body follows `.github/pull_request_template.md`.
- The setup commits went directly to `main`, because a new repo has no base to open a pull request against. Every change after setup goes through a pull request.

## Docs

Update the doc in the same pull request as the change it describes. A decision that changes gets a new entry in `docs/DECISIONS.md`. Finish a milestone by marking it done in `docs/ROADMAP.md` with what proved it.
