# Decisions

What is settled, what a trial decides later, what the user decides, and what is open.

The design comes from the project brief "Cycle — coach-athlete tracking platform" of 2026-12-14. The project is now called spotter.

Each entry says what is true now. Fix the wording of an entry by editing it. To change what an entry decides, add a new entry that supersedes it, and say why. Never reuse an ID. A settled entry is reopened only with new evidence.

## Product

**D1. The program in force and everything the athlete did, in one place.** The problem: the stale PDF, scattered check-ins, videos lost in a chat thread.

**D2. Goal: a portfolio project for a full-stack Java developer.** Rich domain model, role- and ownership-based security, versions, scheduled jobs, tests and deployment.

**D3. Three versions delivered in order.** V1 is done and deployed before V2 starts. See `docs/ROADMAP.md`.

**D4. Out of scope:** native mobile app (the front end is responsive), nutrition, coach payments.

**D5. Three roles: coach, athlete, admin.** An athlete belongs to exactly one coach. Only a coach signs up alone; an athlete arrives by invitation.

## Domain

**D6. An assigned program is never edited in place.** Publishing creates the next version, frozen, which applies from the next session. A logged session points to the version it followed (R2).

**D7. Publishing is protected by optimistic locking.** Two simultaneous publications: one succeeds, the other gets a 409.

**D8. A load is expressed in kg, in % of max, or in RPE.** A % of max is computed from the current max, then rounded to the coach's increment (R3).

**D9. The numbers in the rules are defaults the coach can change.** 2.5 kg increment, 72 h correction window, alert thresholds.

## Architecture

**D10. A modular monolith rather than microservices.** For a single developer, microservices add network and deployment cost for no benefit. Spring Modulith keeps the boundaries, verified by a test. A module can be extracted later if the need appears.

**D11. Modules communicate through events.** The journal publishes; tracking recomputes and raises alerts; notification tells the coach.

**D12. Videos do not pass through the API.** The journal issues a signed URL, limited in time, size and type; the browser uploads straight to Cloud Storage.

**D13. Ownership-based access control on every request, on top of the role.** A resource that belongs to another coach answers 404, so as not to reveal that it exists (R1).

**D14. REST API under `/api/v1`, errors as Problem Details (RFC 9457), documented by springdoc-openapi.**

## Stack

**D15. Java 25 and Spring Boot 4.2, Angular 22.** The latest stable versions in December 2026.

**D16. PostgreSQL and Flyway. Integration tests run on a real PostgreSQL with Testcontainers, never H2.**

**D17. Spring Batch for adherence, alerts, reminders and the weekly summary.**

**D18. Angular Material and CDK, Chart.js through ng2-charts.**

**D19. Tests: JUnit, Mockito, AssertJ, Testcontainers; Angular unit tests; Playwright end to end; JaCoCo in CI.**

**D20. Locally: Docker Compose, Mailpit, fake-gcs-server. No cloud account needed.**

**D21. Online: API on Cloud Run (scales to zero), static front end on Cloudflare, managed PostgreSQL, Cloud Storage.**

**D22. The repository follows rally's method.** Decision docs, one milestone at a time, one command equals CI, checked Conventional Commits, PRs reviewed by CodeRabbit and merged by their author.

**D23. Everything is in English:** code, docs, commits, issues and interface copy.

**D24. The API issues and verifies its own JWTs.** Spring Security signs tokens with HS256 and checks them as an OAuth2 resource server. One key, from the `SPOTTER_JWT_SECRET` environment variable, signs and verifies; the app refuses to start without 32 characters or more. A token carries the user's id as `sub` and the role as `role`, and lives 15 minutes. No external provider: the API is the only party that issues or reads tokens. Settles T1. (The user chose this on 2026-12-15.)

**D25. Deployment waits.** Milestone 1 ends without deployment, and work moves to V1. The Cloud Run, Cloudflare and managed PostgreSQL work becomes its own milestone, scheduled later. Supersedes the part of D3 that requires V1 to be deployed before V2 starts. D21 still describes the target hosting. (The user chose this on 2026-12-15.)

**D26. A migration's version is its creation time.** Files are named `V<yyyyMMddHHmm>__<what_it_does>.sql`, so branches written in parallel never collide on a version. Flyway runs with `out-of-order` on, because branches merge in any order. `scripts/check.sh` rejects any other name.

**D27. A shared kernel, open to every module.** `shared` holds the caller's identity (`CurrentUser`, `Role`, `TokenIssuer`), error responses (`ResourceNotFound`) and the API docs setup. It holds no business rule. Everything else belongs to one of the six modules.

## Decided by trial at the milestone

**T1. Authentication.** Settled by D24: the API issues its own JWTs.

**T2. Managed PostgreSQL.** Cloud SQL, Neon or another, at the cost of a portfolio project that sleeps most of the time. Trial at the deployment milestone (D25).

**T3. Program editor.** CDK drag and drop or nested forms; prototype both at milestone 2.

## Left to the user

**U1. What the athlete sees when a version changes mid-week.** A notice, a history, or nothing.

**U2. Public demo accounts.** Passwords published in the README, or a one-click demo sign-in.

## Open questions

**O1. Token refresh.** D24 sets a 15-minute lifetime. Whether a refresh token keeps a user signed in longer is open; until then the user signs in again.

**O2. Can a session that counts as done at half its sets (R5) still be completed after 72 h (R6)?**

**O3. "Half of the sets" (R5) for an odd number of sets.** Round up or down.
