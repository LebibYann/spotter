# spotter

**The program in force, and everything the athlete actually did. In one place.**

spotter is a web platform where athletes find a coach, subscribe, and follow the plan the coach builds for them, while the coach follows what they really do: sets, loads, RPE, check-ins, technique videos. No more stale PDF on WhatsApp: every published change creates a new version, and the athlete always sees the one in force.

> In the gym, the *spotter* stands behind the bar during your set. They see everything, and step in when you start to fail.

## Status

**Milestone 2: V1, the coached path.** The skeleton runs locally with sign-in by token; the features come next. Deployment waits for its own milestone. See the [roadmap](docs/ROADMAP.md).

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

Java 25 · Spring Boot 4.2 · Spring Modulith 2 · Spring Security (JWT) · PostgreSQL + Flyway · Spring Batch · Angular 22 · Angular Material · Testcontainers · Playwright · Docker Compose · GitHub Actions · Cloud Run · Cloudflare.

Details and reasons: [architecture](docs/ARCHITECTURE.md) and [decisions](docs/DECISIONS.md).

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
