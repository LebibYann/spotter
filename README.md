# spotter

**The program in force, and everything the athlete actually did. In one place.**

spotter is a web platform where athletes find a coach, subscribe, and follow the plan the coach builds for them, while the coach follows what they really do: sets, loads, RPE, check-ins, technique videos. No more stale PDF on WhatsApp: every published change creates a new version, and the athlete always sees the one in force.

> In the gym, the *spotter* stands behind the bar during your set. They see everything, and step in when you start to fail.

## Status

Milestone 2, the coached path, is done. A coach builds a program, athletes subscribe and log their sessions at computed loads, and the coach sees adherence. The [Playwright journey](web/e2e/journey.spec.ts) proves it in every CI run.

The work now is milestone 2b, **Showable V1**: a real design, a coach side that answers "who is on track?", and no lost log. Nothing is deployed yet. Deployment, coaching depth and training cycles follow, in that order. See the [roadmap](docs/ROADMAP.md).

## Run it locally

```sh
docker compose up --build
```

Open http://localhost:4200. The page says whether the API is up. No cloud account is needed.

To look around without signing up, open **Sign in** and choose **Try as coach** or **Try as athlete**: one click signs you in to a demo account with invented data, reset every hour.

## The coached path, end to end

![A coach builds a four-week program, three athletes subscribe, the coach edits one athlete's session and publishes version 2, an athlete logs today's session at the computed load, the coach sees adherence, and the athlete ends the subscription.](docs/media/journey.gif)

The [Playwright journey](web/e2e/journey.spec.ts) plays this on the compose stack in every CI run, with accounts it creates itself. Run it on a stack you started with `cd web && npx playwright test`.

## Stack

**Runs today**, checked against `api/pom.xml`, `web/package.json` and `compose.yaml`:

- **API:** Java 25, Spring Boot 4.2, Spring Modulith 2, Spring Data JPA, Spring Security with JWTs the API issues itself, springdoc-openapi, PostgreSQL 18 with Flyway.
- **Front end:** Angular 22 with Angular Material.
- **Tests:** JUnit with Testcontainers on a real PostgreSQL, JaCoCo, Vitest, Playwright.
- **Local stack:** Docker Compose starts PostgreSQL, the API and the front end. It also starts Mailpit and fake-gcs-server, which the API does not use yet.
- **CI:** GitHub Actions runs `scripts/check.sh`.

**Planned**, not in the code yet:

- Spring Batch, for alerts and summaries (milestone 4).
- Chart.js through ng2-charts, for charts.
- Cloud Run, Cloudflare, managed PostgreSQL and Cloud Storage, at the deployment milestone.
- Micrometer, Prometheus and Grafana (milestone 5).

Details and reasons: [architecture](docs/ARCHITECTURE.md) and [decisions](docs/DECISIONS.md).

## Read these first

- **[D34](docs/DECISIONS.md), the program editor.** Two editors were built on the same program and given the same task. The decision records what each one did.
- **[D35](docs/DECISIONS.md), one call across modules.** Why `journal` marks a planned session logged with a direct call and not an event.
- **[`VersionMove`](api/src/main/java/io/github/lebibyann/spotter/programs/internal/VersionMove.java), rule R2.** A pure function that decides what happens to each session of an athlete's plan when the coach publishes a new version. [`VersionMoveTests`](api/src/test/java/io/github/lebibyann/spotter/programs/internal/VersionMoveTests.java) runs it without Spring.
- **[D43](docs/DECISIONS.md), staying signed in.** A rotating refresh token, and the cost of its reuse grace period.

## Where to read what

| Document | Contents |
|---|---|
| [ROADMAP](docs/ROADMAP.md) | The milestones and what proves each one done |
| [DECISIONS](docs/DECISIONS.md) | What is settled, what a trial decides, what is open |
| [RULES](docs/RULES.md) | The business rules and the test that covers each |
| [ARCHITECTURE](docs/ARCHITECTURE.md) | The modules and the boundaries that hold |
| [CONVENTIONS](docs/CONVENTIONS.md) | Code, tests, commits, branches |
| [GLOSSARY](docs/GLOSSARY.md) | The domain words |
| [CONTRIBUTING](CONTRIBUTING.md) | Take a task, review, merge |

## Results

Coverage, response times and concurrency tests will appear here, as measured values only.
