# Roadmap

Milestones and what makes each one done. A milestone is done when it works, not on a date.

**One milestone at a time.** Do not start milestone N+1 until milestone N is done (D3, D25). When something from a later milestone looks easy, file an issue and move on.

**The order.** Milestone 2b, Deployment, Coaching depth, Training cycles, then milestones 3, 4 and 5. The project owner approved this order.

IDs D, T, U and O point into `docs/DECISIONS.md`. R points into `docs/RULES.md`.

## Milestone 0. Setup. Done.

The docs, the conventions, the commit lint and CI.

*Done when:* `scripts/check.sh` passes locally and in CI, and the commit lint rejects planted messages.

*What proved it (2026-12-15):* `scripts/check.sh` passed locally and in the CI run on `main`, and it rejected the four planted commit messages.

## Milestone 1. The skeleton. Done.

Monorepo with `api/` (Spring Boot) and `web/` (Angular), `docker compose up`, a health endpoint, Flyway, a first Testcontainers test and the Modulith verification. Deployment moved to its own milestone (D25).

*Done when:* a push to `main` passes CI, and `docker compose up` shows the API's status on the local page.

*What proved it (2026-12-15):* CI passed on `main` after the skeleton merged. `docker compose up --build` started all five services, and `/actuator/health` answered `UP` with the database `UP`, directly and through the web container. The foundations that follow set up T1 (D24), the module packages, migration names (D26) and the front-end shell.

## Milestone 2. V1: the coached path. Done.

Sign-up for coaches and athletes (D28), the coach directory (D29), subscriptions with acceptance, a maximum and auto-accept (D30), exercise library, program editor, versions, per-athlete plans and edits (D31), athlete log, athlete page for the coach. Split by D33.

*Done when:* on the local stack, three athletes find a coach in the directory and subscribe, one accepted by hand and two by auto-accept; the coach creates a four-week program, assigns it to the three, edits one athlete's session and publishes version 2, and the edited session stays as edited; an athlete logs today's session with computed loads (R3); the coach sees adherence (R5); an athlete who ends the subscription keeps their history and the coach loses access. The Playwright journey proves it in CI. The R1 (isolation), R2 (versions and per-athlete edits) and publication concurrency tests pass. The README shows the GIF and the demo accounts.

*What proved it (2026-12-17):* the Playwright journey, `web/e2e/journey.spec.ts`. `scripts/check.sh` runs it on the compose stack, so every CI run plays the path above (PR #60). T3, U1 and U2 were settled by D34, D38 and D39.

## Milestone 2b. Showable V1. In progress.

The app looks and feels finished: no lost log, a real design, and a coach side that answers "who is on track?". Issues #61 to #82, in the GitHub milestone "Milestone 2b. Showable V1".

Done so far: a corrected log drops its estimated maxes (#61), demo and real accounts stay apart in the coach directory (#62), typed sets survive until saved (#63), an expired token no longer loses the page (#64), and a rotating refresh token keeps a user signed in (#65, D43), the app has a theme of its own (#69, D45), each role has navigation and a page shell (#70, D46), the home page is a landing page that leads to the demo (#71), and the coach's athlete page answers "is this athlete on track?" with a strip of sessions, the last session planned against done, and what is coming (#73, D47).

Still to do: one time zone for "today" (#68), logging that is fast on a phone (#74), an athlete home that opens on today's session (#75), optional RPE (#76), coach notes on sessions and exercises (#77), the athlete's max recorded by the coach (#78), a program editor that suits a real block (#79), the kilograms the athlete was given (#72), an athletes page that shows who needs attention (#80), finished secondary pages with empty and loading states (#81), faster CI (#67), these docs (#66), and demo data that tells a story (#82).

*Done when:* a visitor opens the landing page and is in the demo in one click. As the demo coach, they see on one screen which athletes need attention, open one athlete and read planned and given kilograms side by side, and record an athlete's max. As the demo athlete, they land on today's session and log it with one tap per set on a phone-width screen. The app has its own theme, navigation for each role, and no page that is a dead end or looks half built. The README shows the GIF recorded again on the new demo data, and the Playwright journey passes in CI.

## Deployment. After milestone 2b.

API on Cloud Run, front end on Cloudflare, managed PostgreSQL and Cloud Storage (D21). Deferred by D25. Issues #83 to #87, in the GitHub milestone "Deployment".

*Done when:* a push to `main` that passes CI deploys the API and the front end with no manual step. The live site serves both from one origin with security headers (#86) and runs on a production configuration (#84). Sign-up on the public site is limited against abuse (#83). The demo reset is safe on a host that sleeps (#85), and the demo is the front door.

*Decide here:* T2 (managed PostgreSQL).

## Coaching depth. After deployment.

What a real coach and athlete need next. Issues #88 to #94, in the GitHub milestone "Coaching depth".

*Done when:* a log made against a plan that changed meanwhile is refused (#88). An athlete sees their past sessions and last performance (#89). An athlete and a coach comment on a logged session (#90). An estimated max takes RPE into account (#91). A coach prescribes different sets within one exercise (#92). Sessions fall on the athlete's training days and the athlete can move them (#93). `docs/ARCHITECTURE.md` records how events and errors work across modules (#94).

## Training cycles. After coaching depth.

A coach builds a program from cycles (D40): the cycle's length and deload week, each week's load per exercise as a % of max, the training max increase after each cycle, and a deload that cuts sets or reps as well as load.

*Done when:* on the local stack, a coach sets up a four-week cycle with a deload in week 4, the athlete's loads follow the weekly % of their max, and starting the next cycle raises the training max by the coach's increase.

## Milestone 3. Self-coached athletes and reviews

An athlete without a coach writes and logs their own sessions (D28). An athlete asks a coach for a review of a period; the coach writes feedback and suggests changes the athlete accepts or rejects (D32).

*Done when:* on the local stack, an athlete with no coach writes a week from an external program and logs it; a coach who takes reviews reads that week, suggests two changes, the athlete accepts one, and the coach loses access when the review closes. A coach who refuses reviews from athletes they do not coach cannot be asked.

## Milestone 4. V2: tracking and alerts

Configurable weekly check-in, adherence per week and per cycle, alerts (R7), coach comments, videos through signed URLs, reminder and summary batch jobs.

*Done when:* on the demo data, the batch creates the three expected alert types and the coach receives their summary in Mailpit; a video reaches storage without passing through the API.

## Milestone 5. V3: extras

Automatic progression (R8), max retests, PDF export, observability (Micrometer, Prometheus, Grafana).

*Done when:* each delivered extra has its test, and the Grafana dashboard shows real API metrics.
