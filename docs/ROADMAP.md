# Roadmap

Milestones and what makes each one done. A milestone is done when it works, not on a date.

**One milestone at a time.** Do not start milestone N+1 until milestone N is done (D3, D25). When something from a later milestone looks easy, file an issue and move on.

IDs D, T, U and O point into `docs/DECISIONS.md`. R points into `docs/RULES.md`.

## Milestone 0. Setup. Done.

The docs, the conventions, the commit lint and CI.

*Done when:* `scripts/check.sh` passes locally and in CI, and the commit lint rejects planted messages.

*What proved it (2026-12-15):* `scripts/check.sh` passed locally and in the CI run on `main`, and it rejected the four planted commit messages.

## Milestone 1. The skeleton. Done.

Monorepo with `api/` (Spring Boot) and `web/` (Angular), `docker compose up`, a health endpoint, Flyway, a first Testcontainers test and the Modulith verification. Deployment moved to its own milestone (D25).

*Done when:* a push to `main` passes CI, and `docker compose up` shows the API's status on the local page.

*What proved it (2026-12-15):* CI passed on `main` after the skeleton merged. `docker compose up --build` started all five services, and `/actuator/health` answered `UP` with the database `UP`, directly and through the web container. The foundations that follow set up T1 (D24), the module packages, migration names (D26) and the front-end shell.

## Milestone 2. V1: the coached path. In progress.

Sign-up for coaches and athletes (D28), the coach directory (D29), subscriptions with acceptance, a maximum and auto-accept (D30), exercise library, program editor, versions, per-athlete plans and edits (D31), athlete log, athlete page for the coach. Split by D33.

*Done when:* on the local stack, three athletes find a coach in the directory and subscribe, one accepted by hand and two by auto-accept; the coach creates a four-week program, assigns it to the three, edits one athlete's session and publishes version 2, and the edited session stays as edited; an athlete logs today's session with computed loads (R3); the coach sees adherence (R5); an athlete who ends the subscription keeps their history and the coach loses access. The Playwright journey proves it in CI. The R1 (isolation), R2 (versions and per-athlete edits) and publication concurrency tests pass. The README shows the GIF and the demo accounts.

*Decide here:* T3 (program editor), U1, U2. Settled by D34, D38 and D39.

## Milestone 3. Self-coached athletes and reviews

An athlete without a coach writes and logs their own sessions (D28). An athlete asks a coach for a review of a period; the coach writes feedback and suggests changes the athlete accepts or rejects (D32).

*Done when:* on the local stack, an athlete with no coach writes a week from an external program and logs it; a coach who takes reviews reads that week, suggests two changes, the athlete accepts one, and the coach loses access when the review closes. A coach who refuses reviews from athletes they do not coach cannot be asked.

## Milestone 4. V2: tracking and alerts

Configurable weekly check-in, adherence per week and per cycle, alerts (R7), coach comments, videos through signed URLs, reminder and summary batch jobs.

*Done when:* on the demo data, the batch creates the three expected alert types and the coach receives their summary in Mailpit; a video reaches storage without passing through the API.

## Milestone 5. V3: extras

Automatic progression (R8), max retests, PDF export, observability (Micrometer, Prometheus, Grafana).

*Done when:* each delivered extra has its test, and the Grafana dashboard shows real API metrics.

## Deployment. Not scheduled.

API on Cloud Run, front end on Cloudflare, managed PostgreSQL and Cloud Storage (D21). Deferred by D25.

*Done when:* a push to `main` passes CI, publishes the image and deploys the API and the front end, and the live page shows the API's status.

*Decide here:* T2 (managed PostgreSQL).

## Training cycles. After deployment.

A coach builds a program from cycles (D40): the cycle's length and deload week, each week's load per exercise as a % of max, the training max increase after each cycle, and a deload that cuts sets or reps as well as load.

*Done when:* on the local stack, a coach sets up a four-week cycle with a deload in week 4, the athlete's loads follow the weekly % of their max, and starting the next cycle raises the training max by the coach's increase.
