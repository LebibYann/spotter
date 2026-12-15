# Roadmap

Milestones and what makes each one done. A milestone is done when it works, not on a date.

**One milestone at a time.** Do not start milestone N+1 until milestone N is done and deployed (D3). When something from a later milestone looks easy, file an issue and move on.

IDs D, T, U and O point into `docs/DECISIONS.md`. R points into `docs/RULES.md`.

## Milestone 0. Setup. Done.

The docs, the conventions, the commit lint and CI.

*Done when:* `scripts/check.sh` passes locally and in CI, and the commit lint rejects planted messages.

*What proved it (2026-12-15):* `scripts/check.sh` passed locally and in the CI run on `main`, and it rejected the four planted commit messages.

## Milestone 1. The skeleton that deploys. In progress.

Monorepo with `api/` (Spring Boot) and `web/` (Angular), `docker compose up`, a health endpoint, Flyway, a first Testcontainers test, the Modulith verification, and deployment to Cloud Run and Cloudflare.

*Done when:* a push to `main` passes CI, publishes the image and deploys the API and the front end, and the live page shows the API's status.

*Decide here:* T1 (authentication), T2 (managed PostgreSQL).

## Milestone 2. V1: the core

Coach sign-up, athlete invitations, exercise library, program editor, versions, assignment, athlete log, athlete page for the coach.

*Done when:* online, a coach creates a four-week program, assigns it to three athletes and publishes version 2; an athlete logs today's session with computed loads (R3); the coach sees adherence (R5). The Playwright journey proves it in CI. The R1 (isolation), R2 (versions) and publication concurrency tests pass. The README shows the GIF, the link and the demo accounts.

*Decide here:* T3 (program editor), U1, U2.

## Milestone 3. V2: tracking and alerts

Configurable weekly check-in, adherence per week and per cycle, alerts (R7), coach comments, videos through signed URLs, reminder and summary batch jobs.

*Done when:* on the demo data, the batch creates the three expected alert types and the coach receives their summary in Mailpit; a video reaches storage without passing through the API.

## Milestone 4. V3: extras

Automatic progression (R8), max retests, PDF export, observability (Micrometer, Prometheus, Grafana).

*Done when:* each delivered extra has its test, and the Grafana dashboard shows real API metrics.
