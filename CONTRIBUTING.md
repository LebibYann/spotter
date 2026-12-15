# Contribute to spotter

## Prepare a clone

```sh
scripts/setup.sh     # turns on the commit-msg hook
scripts/check.sh     # what CI runs
```

From milestone 1, `docker compose up` starts PostgreSQL, Mailpit, fake-gcs-server, the API and the front end, with no cloud account. Use invented data in tests, screenshots, issues and agent conversations.

## Pick a task

1. Read the [current milestone](docs/ROADMAP.md). Check open [issues](https://github.com/LebibYann/spotter/issues) and [pull requests](https://github.com/LebibYann/spotter/pulls) for overlap.
2. If the task has no issue yet, open one with the [task template](.github/ISSUE_TEMPLATE/task.md). Assign it to yourself. Include the acceptance criteria, exclusions, decisions and dependencies. For an endpoint shared by `api/` and `web/`, agree in the issue first on an example request, response and error (Problem Details).
3. Follow the [conventions](docs/CONVENTIONS.md). One issue, one human owner, one branch.
4. Give your agent the issue and [AGENTS.md](AGENTS.md). Keep the handoff in the issue: the branch, what works, what remains, and any blocker.

## Review and merge

- **Author.** Read the whole diff, exercise the change and run `scripts/check.sh` before pushing. Use the [PR template](.github/pull_request_template.md). Distinguish your own checks from agent reports. Name anything unverified.
- **AI review.** [CodeRabbit](.coderabbit.yaml) reviews each PR when it leaves draft. If no review starts, comment `@coderabbitai review`. Fix or answer every comment: `main` requires resolved conversations. Its review is advisory.
- **Merging.** The author merges their own PR after `check` passes, CodeRabbit has reviewed the latest commit and conversations are resolved. The project owner, `@LebibYann`, decides product questions.
