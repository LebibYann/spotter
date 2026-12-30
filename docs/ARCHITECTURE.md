# Architecture

How spotter is laid out and which boundaries hold. The reasons are in `docs/DECISIONS.md`.

**Milestone 2 is done and milestone 2b is under way.** The seven module packages exist. `identity` holds coach and athlete sign-up, sign-in, the rotating refresh token and sign-out (D43), `GET /api/v1/me` (the caller's id, role and name), coach profiles and settings, the directory and subscriptions, exposes `Coaches` and `Roster`, and publishes `SubscriptionStarted` and `SubscriptionEnded`; where the demo runs, it adds the demo sign-in, exposes `DemoAccounts` and publishes `DemoAccountsReset`, which `journal`, `programs`, `exercises` and `tracking` answer by deleting the demo accounts' rows; `demo` seeds and resets the demo data through the API (D41); `exercises` serves the library and exposes `ExerciseCatalog`; `journal` keeps athletes' maxes (R4) and exposes `Maxes`, shows athletes their sessions with computed loads (R3) and marks those a new version moved (D38), records and corrects logged sessions with the target each exercise had then (R3, R6), lets a coach read their athlete's maxes and the sessions they assigned, with targets in kg and each logged set compared with its target (R1, R9), exposes `ShortSets`, which says which logs carry an R9 mark, and publishes `SessionLogged` and `SessionCorrected`; `programs` holds drafts and frozen versions (D6, D7), with the coach's session titles and notes (D48), assigns them as per-athlete plans that follow new versions (D31, R2), lets a coach edit one athlete's planned session, exposes `Schedule`, `PlanLogging` and the load rule `TargetLoad` (R3), and listens to `SubscriptionEnded`; `tracking` keeps the sets logged per session from `SessionLogged` and `SessionCorrected` and serves a coach their athlete's adherence (R5), with each planned session's status (D47); `notification` is empty. The shared kernel holds security, errors and API docs. Each boundary says when it is built.

## Layout

```
api/          the Spring Boot API, the one back-end deployable (to run on Cloud Run, D21)
web/          the Angular front end, static (to run on Cloudflare, D21)
scripts/      the check that equals CI, and the gates it runs
docs/         decisions, rules, conventions
compose.yaml  PostgreSQL, Mailpit, fake-gcs-server, the API and the front end, locally
```

## API modules

A modular monolith (D10) in seven Spring Modulith modules, each one package under `api/src/main/java/.../spotter/`.

| Module | Role |
|---|---|
| `identity` | accounts, roles, coach profiles and settings, the directory, subscriptions, JWTs |
| `exercises` | shared library and coach-specific exercises |
| `programs` | drafts, frozen versions, assignments, per-athlete plans, load computation (R2, R3, R8) |
| `journal` | logged sessions and sets, maxes, corrections, signed URLs (R4, R6) |
| `tracking` | adherence, check-ins, alerts, batch jobs (R5, R7) |
| `notification` | outgoing email |
| `demo` | seeds the demo data through the API and resets it, only where the demo runs (D39, D41) |
| `shared` | open to all (D27): `CurrentUser`, `Role`, `TokenIssuer`, `ResourceNotFound`, OpenAPI setup, and the `Clock` in the API's one zone with `GET /api/v1/today` (D44). No business rule. |

A module keeps its public API in its root package and everything else in subpackages such as `internal`. Controllers live in `internal`: they are reached over HTTP, not by another module.

The front end calls only the API. When an athlete logs a session, `journal` publishes an event; `tracking` recomputes and raises alerts; `notification` tells the coach (D11).

## Front end

```
web/src/app/core/auth/   Session (the token, in memory), RefreshToken, the interceptor that sends it, the role guard
web/src/app/shared/shell/  the shell: navigation, user menu, the `main` the skip link targets
web/src/app/features/    one folder per area: home, sign-in, coach, athlete, admin
```

The access token lives in memory only. On start, the app asks `RefreshToken` for one from the refresh cookie (D43). The interceptor sends the token to `/api/` only, and never to `/api/v1/auth/`. On a 401 it refreshes silently, one request shared by every caller, then resends the request once; only if the refresh fails does it ask `Reauthentication` to sign the same user in again. `core/auth` declares that seam; `features/sign-in` provides the dialog behind it, in `app.config.ts`.

Each role has a lazy route group behind `requireRole`, in `features/<role>/<role>.routes.ts`. A feature adds its pages to its role's routes file and leaves `app.routes.ts` alone. The group's first route is the role's shell (`CoachShell`, `AthleteShell`; `PlainShell` for the public pages and the admin), which draws the navigation, the user menu and the page's `main` around the child routes (D46). Give every route a `title`: `AppTitleStrategy` turns it into the document title.

## Boundaries

Each boundary keeps a later choice cheap or a claim testable. Do not work around one. Change it with a decision entry.

1. **A module uses only another module's public API.** Internal classes stay in an `internal` subpackage. The `ApplicationModules.verify()` test fails the build otherwise. Built at milestone 1. (D10)
2. **Modules communicate through events, not direct calls, except reads through a public API, and `journal` marking a planned session logged through `PlanLogging` (D35).** (D11)
3. **Business rules are pure functions, tested without Spring.** Everything arrives as an argument: no repository, no system clock (time arrives as a `Clock` or an argument). (R1 to R8)
4. **Every request checks the role and the owner.** A controller takes `CurrentUser` as a parameter; no other code reads the security context. A query for an owned resource filters by owner, for example `findByIdAndCoachId`, and an empty result throws `ResourceNotFound`, so a stranger's resource and a missing one both answer 404. An access test per endpoint proves it. Built at milestone 2: `CurrentUser`, `ResourceNotFound`. (D13, D24)
5. **A published version is read-only.** No endpoint or method changes it. The demo reset deletes the demo coach's versions with the rest of the demo (D41). Built at milestone 2: `ProgramVersion` is immutable and its repository only saves and reads. (D6)
6. **External data is validated where it enters** with Bean Validation: request bodies, configuration, Cloud Storage responses.
7. **Secrets arrive through environment variables.** Never in the repository, never in an image.
8. **Videos do not cross the API.** (D12)
9. **The schema changes only through a new Flyway migration,** named by its creation time (D26). Migrations apply at startup. (D16)
