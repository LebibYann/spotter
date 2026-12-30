# Decisions

What is settled, what a trial decides later, what the user decides, and what is open.

The design comes from the project brief "Cycle — coach-athlete tracking platform" of 2026-12-14. The project is now called spotter.

Each entry says what is true now. Fix the wording of an entry by editing it. To change what an entry decides, add a new entry that supersedes it, and say why. Never reuse an ID. A settled entry is reopened only with new evidence.

## Product

**D1. The program in force and everything the athlete did, in one place.** The problem: the stale PDF, scattered check-ins, videos lost in a chat thread.

**D2. Goal: a portfolio project for a full-stack Java developer.** Rich domain model, role- and ownership-based security, versions, scheduled jobs, tests and deployment.

**D3. Three versions delivered in order.** V1 is done and deployed before V2 starts. See `docs/ROADMAP.md`. The count is superseded by D33.

**D4. Out of scope:** native mobile app (the front end is responsive), nutrition, coach payments.

**D5. Three roles: coach, athlete, admin.** An athlete belongs to exactly one coach. Only a coach signs up alone; an athlete arrives by invitation. Sign-up superseded by D28, invitations by D30.

## Domain

**D6. An assigned program is never edited in place.** Publishing creates the next version, frozen, which applies from the next session. A logged session points to the version it followed (R2). Refined by D31: each athlete's plan is an editable copy of a version.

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

**D24. The API issues and verifies its own JWTs.** Spring Security signs tokens with HS256 and checks them as an OAuth2 resource server. One key, from the `SPOTTER_JWT_SECRET` environment variable, signs and verifies; the app refuses to start without 32 characters or more. A token carries the user's id as `sub` and the role as `role`, and lives 15 minutes; how a user stays signed in longer is D43. No external provider: the API is the only party that issues or reads tokens. Settles T1. (The user chose this on 2026-12-15.)

**D25. Deployment waits.** Milestone 1 ends without deployment, and work moves to V1. The Cloud Run, Cloudflare and managed PostgreSQL work becomes its own milestone, scheduled later. Supersedes the part of D3 that requires V1 to be deployed before V2 starts. D21 still describes the target hosting. (The user chose this on 2026-12-15.)

**D26. A migration's version is its creation time.** Files are named `V<yyyyMMddHHmm>__<what_it_does>.sql`, so branches written in parallel never collide on a version. Flyway runs with `out-of-order` on, because branches merge in any order. `scripts/check.sh` rejects any other name.

**D27. A shared kernel, open to every module.** `shared` holds the caller's identity (`CurrentUser`, `Role`, `TokenIssuer`), error responses (`ResourceNotFound`) and the API docs setup. It holds no business rule. Everything else belongs to one of the six modules.

## Coaching relationships

These entries record the user's choices of 2026-12-15 on how athletes and coaches find and work with each other.

**D28. Coaches and athletes both sign up alone.** An athlete no longer needs an invitation, and can use spotter without a coach: they write their own sessions, for example from a program found elsewhere, and log them (milestone 3). Admins are still not created by sign-up. Supersedes the sign-up part of D5.

**D29. Athletes find coaches in a directory.** Every coach has a public profile: name, sports, bio, and whether they take subscriptions and review requests. A signed-in user searches the directory. There is no access link: a coach is reached only through the directory and a request.

**D30. A subscription is requested and accepted.** An athlete has at most one coach at a time. The athlete requests a subscription from a coach's profile; it stays pending until the coach accepts or declines. A coach can set a maximum number of athletes, and turn on auto-accept, which accepts requests until that maximum is reached. When a new subscription starts, the previous one ends. Either side can end a subscription. The athlete keeps all their history; the coach loses access to it. Payment, if any, happens outside spotter (D4). Supersedes the invitation part of D5.

**D31. Each athlete follows their own copy of the plan.** Assigning a program copies its latest version into the athlete's plan from a start date. The coach can edit any planned session of that plan for that athlete only. A published version stays frozen (D6). When the coach publishes a new version, the athlete's upcoming sessions that were not edited by hand move to it; sessions edited by hand stay as edited and are flagged for the coach. A logged session keeps what was planned when it was done. Refines D6 and R2.

**D32. An athlete can ask a coach for a review.** Any athlete can request one, including one who follows an external program; a coach setting says whether they take review requests from athletes they do not coach. The athlete picks a period. During the review, the coach reads that period's logged sessions and maxes, writes feedback, and can suggest changes to the athlete's upcoming sessions, which the athlete accepts or rejects one by one. The coach's access ends when the review closes. Milestone 3.

**D33. Milestone 2 is split.** Milestone 2 keeps the coached path: sign-up for both roles, the directory, subscriptions, the program editor, per-athlete plans, logging and the coach's athlete page. Self-coached athletes and reviews (D28, D32) become milestone 3. Tracking and alerts move to milestone 4, the extras to milestone 5. Supersedes the "three versions" count in D3.

## Program editor

**D34. The program editor is nested reactive forms, with buttons to add, move and remove.** Settles T3. Both options were prototyped on the same program, one week of two sessions with exercises from the library, and given the same task: add an exercise to session 1, move one to session 2, change a set count. Observed on 2026-12-15, in Chrome through Playwright and in component tests:

- Keyboard. CDK drag and drop 22.3.3 listens only to `mousedown` and `touchstart`. No drag item was reachable with Tab, and Space, arrows and Enter moved nothing. The Up, Down and Remove buttons of the forms prototype worked from the keyboard. A CDK editor needs those buttons anyway.
- Mouse and touch. CDK drags worked with the mouse, and with touch at 390 px wide, from the library and between sessions. The drop position followed the pointer only roughly.
- Tests. The forms prototype did the task in a component test driven through the DOM. In jsdom the same CDK drags changed nothing, because jsdom has no layout. A CDK editor is testable only in Playwright, or by calling its drop handler directly.
- Typing. The CDK prototype kept the plan in one immutable signal, so each keystroke rebuilt the list (Angular warning NG0956) and the field lost focus. A fix needs a stable key for each item, and the API's plan has none. A form keeps one control per field.
- Size. Built with `ng build`, the CDK prototype's lazy chunk was 58.84 kB (14.38 kB transferred), the forms one 2.93 kB (1.17 kB): the forms code is already loaded by the exercise library.
- Types. One drop handler receives both library exercises and planned exercises, which needed a cast.

The cost: moving an exercise to another session is a remove, then an add. Drag and drop can be added over the form arrays later if coaches ask for it.

## Logging

**D35. The journal marks a planned session logged through a direct call.** A logged session must stop following new versions (R2), and the flag lives in `programs`. An event from `journal` would need `programs` to listen to it, but `programs` is already a dependency of `journal` (`Schedule`, `TargetLoad`), so the modules would form a cycle, which Spring Modulith rejects. `journal` therefore calls `PlanLogging.markLogged` in the transaction that records the log. It locks the program row, then the session row, in the order publishing, assigning and hand edits use, so a publication or an edit either finishes first or waits and finds the session logged. This is the one write across modules outside events; it refines boundary 2 of `docs/ARCHITECTURE.md` (D11).

## Owner decisions of 2026-12-16

**D36. "Half of the sets" rounds up.** A session with n planned sets counts as done once at least ceil(n / 2) sets are logged: 3 of 5, 2 of 4 (R5). Settles O3. Rounding down would count a session done with fewer than half its sets.

**D37. A log locks 72 h after it is first logged, whatever adherence counts.** Missing sets cannot be added after the window: adherence (R5) uses what was logged, and R6 stays as written. Settles O2. A lock at the end of the week was considered and not kept.

**D38. A session moved by a new version shows a badge to the athlete.** When publishing moves an upcoming session to a new version (R2), the athlete's view marks it "updated to version N". There is nothing to dismiss and no read state to keep. Settles U1.

**D39. The demo is tried with a one-click sign-in.** The home page and the sign-in page offer "Try as coach" and "Try as athlete" (the home page since #71) on seeded demo data, which is reset so one visitor's changes do not stay for the next. The demo sign-in exists only where the demo runs; no password is published. Settles U2.

**D40. Coach-defined training cycles get their own milestone, after deployment.** A coach sets a cycle's length and its deload week, each week's load per exercise as a % of max, the increase of the training max after each cycle, and whether the deload cuts sets or reps as well as load. Common practice is a lighter week every four to six weeks rather than a full break. Milestone 2 stays as it is: a coach already writes a block with rising % and a deload week by hand, on top of R3.

## Demo

**D41. The demo is a module that seeds through the API and resets by erasing what the demo accounts own.** Implements D39. *Approved by the project owner: it adds the one exception to boundary 5.*

- **Switch.** `spotter.demo.enabled`, off by default and in every test except the demo's own. Off, the demo sign-in routes, the demo accounts service and the resets do not exist. The compose stack turns it on.
- **Accounts.** `account.demo` flags the four seeded accounts, found by fixed `.invalid` emails (RFC 2606, no mailbox can hold them). Each gets the hash of a random password that is then forgotten, and password sign-in refuses a demo account whatever is sent. The demo sign-in reaches only flagged accounts. If a demo email belongs to an account that is not flagged, the start fails instead of taking it over.
- **Separation.** A demo account and a real one never subscribe to each other: every visitor shares the demo coach, who would see a real athlete's data, and the reset would delete it. The coach directory and coach profiles follow the same line: a demo visitor lists demo coaches only, anyone else real ones, and a coach from the other side answers 404 (R1).
- **Seed.** The `demo` module calls the API over HTTP as the coach and the athletes would, with tokens from `TokenIssuer`. The data passes every rule and follows the modules as they change, with no new write API in another module and no SQL into another module's tables.
- **Reset.** On start, so a fresh deployment has its data, then every `spotter.demo.reset-every` (an hour). `identity` keeps the accounts and their ids, publishes `DemoAccountsReset` inside its transaction, and each module deletes the rows it keeps for those accounts, `tracking`, then `journal`, then `programs`, because of the foreign keys. `programs` deletes the demo coach's versions: the one exception to boundary 5. A PostgreSQL advisory lock keeps two instances from seeding twice. Erase, then seed, ends in the same state whatever a visitor did.
- **Rejected.** Emptying every table: on the wrong database it would delete real accounts. New demo accounts at each reset: the old data would grow, and the old coaches would stay in the directory. A SQL seed: it skips the rules and breaks when a schema changes.

## Coach access

**D42. A coach reads every max of an athlete they coach, and only the sessions of the plans they assigned.** Maxes describe the athlete, so the current coach needs all of them to set loads (R3). Logged sessions belong to the plan they followed: a former coach's sessions stay private to that coach and the athlete (R1). Once the subscription ends, the coach reads none of it. Decided by the project owner for #47.

## Staying signed in

**D43. A rotating refresh token keeps a user signed in; the access token stays short and in memory.** Settles O1, and replaces the lifetime part of D24: the access token still lives 15 minutes, but a user no longer signs in again when it expires. The alternative, a longer access token, was smaller but weaker: a stolen token cannot be revoked. (The project owner chose this on #65.)

- **Access token.** The JWT of D24, 15 minutes, held in the page's memory only. A reload or a new tab gets a fresh one from the refresh token.
- **Refresh token.** 32 random bytes, opaque, sent in a cookie `spotter_refresh`: `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth`. The API stores only its SHA-256 hash. It lives 14 days from its issue (`spotter.refresh.lifetime`), so a user who comes back within 14 days stays signed in.
- **Family.** Each sign-in or sign-up, demo ones included, starts a family. `POST /api/v1/auth/refresh` takes the cookie, rotates it, and answers a new access token and a new cookie in the same family. Every rotation locks the family's row, so two rotations of one family never interleave.
- **Reuse.** A token presented again after its rotation revokes its whole family, and the user signs in again. Exception: within 30 seconds of the rotation (`spotter.refresh.reuse-grace`), it gets a new token in the same family instead. Two tabs, or two requests, that refresh with the same cookie at once then both stay signed in. The cost: for 30 seconds, a stolen token that was just rotated still works once more. Okta's default grace period is the same 30 seconds.
- **Sign-out.** `POST /api/v1/auth/sign-out` revokes the family of the cookie it gets and clears the cookie.
- **Front end.** On start, the app trades the cookie for an access token. On a 401, the interceptor refreshes silently, one request shared by every caller, and resends the request; only if that fails does it ask the user to sign in again.
- **Origin.** The cookie needs the site and the API on one origin. Locally the Angular dev server and the compose nginx both proxy `/api`. Browsers accept a `Secure` cookie on `http://localhost`, not on another plain-HTTP host such as a LAN address.
- **Rejected.** Keeping the access token in `sessionStorage`: a script injected into the page could read it, and a new tab still had none. Returning the same successor to both racing requests: it would mean storing the token, not its hash.

## Time

**D44. The API counts days in one configured zone, `Europe/Paris` by default.** The shared kernel's `Clock` runs in `spotter.time.zone` (`SPOTTER_TIME_ZONE`), so every module that asks for today (publishing, adherence, estimated maxes) gets the same date. Instants stay instants: only dates depend on the zone. The web app does not read the browser's date to pick today's session: it asks `GET /api/v1/today`, which answers `{"date": "2026-12-24", "zone": "Europe/Paris"}` and needs no token. The journey reads the same endpoint, so it passes at any hour on a machine in any zone. This adds the clock and that endpoint to the shared kernel of D27; neither holds a business rule. (#68)

- **Why.** The clock was UTC and the web app used the browser's date. Between midnight and 01:00 in winter, or 02:00 in summer, Paris was a day ahead of the API: publishing, adherence and estimates used yesterday, and the athlete home looked for a session on another day than the API.
- **Rejected.** A zone per account: coaches and athletes are in one country for now, and a per-account zone needs a setting, a migration and a choice of whose zone counts when a coach and an athlete differ. Out of scope until users in another zone ask for it. Computing the date in the browser with a hard-coded zone: it copies the API's configuration into the front end, which then drifts.

## Look

**D45. The app has its own theme: Material 3 retheme, Barlow served by the app, one date format.** Material takes a custom primary palette built from the accent `#2340C8`; the approved values (chalk `#F4F5F3`, ink `#16181D`, grey `#5B6470`, done `#1E7A45`, short `#B26A00`, missed `#B42B26`) are pinned as CSS tokens in `web/src/styles.scss` and fed to `mat.theme-overrides()`. Text is Barlow, headings and figures are Barlow Condensed with tabular figures. The woff2 files (Latin subset, SIL OFL) are committed under `web/public/fonts/` with their licence, and the page asks no font service for anything. Dates go through one pipe, `appDate`: "Thu 17 Dec" in the current year, "17 Dec 2025" in another, and "yesterday evening" for log times. A status chip (`app-status-chip`) pairs a colour with an icon and a label. Material form fields are outlined; the few native controls (the maxes form and the numeric inputs of the session log) take the same outline from the `outlined-field` class. (#69)

- **Why.** Stock azure and Roboto, browser-blue links, three date formats, two form styles and one chip for every status made the app look unfinished (design review A2, A5, A6, A9).
- **Rejected.** An npm package for the fonts: a new dependency for six static files. Material Symbols from a font service: no page uses a Material icon, and the chip icons are inline SVG. Converting the native controls to Material fields: it changes page templates and specs, which belongs with the log redesign (#74). `#B26A00` as small text: 4.2:1 on white, so the short colour is a fill or a border and `#8F5400` is its text twin.

**D46. Each role has its own shell, and every page has one `h1` and its own title.** The coach's shell is a rail on a desktop and a bottom bar on a phone (Athletes, Programs, Exercises, Settings), with the count of pending requests on Athletes. The athlete's is a top bar on a desktop and a bottom bar on a phone (Today, Maxes, Coach). A user menu shows the name, the role, "Demo account" where the account is one (D41), and Sign out. The coach's home is the athletes page. The current item carries `aria-current="page"`. The route's `title` becomes "Athletes | spotter" through a `TitleStrategy`. A skip link moves focus to `main`. The page title is the `h1`, and the headings below it start at `h2`. Every Material button is a 44 px target. `GET /api/v1/me` gains `name`, because the token and the sign-in answers carry no name and an athlete without a coach has no other call that returns it; a token whose account no longer exists answers 404. (#70; the project owner approved the `name` field on the issue.)

- **Why.** The coach's home was four links run together, the athlete reached the maxes only from the foot of the home page, and no page had an `h1`, a title or a phone layout (design review A1, A3, A4, A10).
- **Rejected.** Reading the name from the coach profile or the athlete's subscription: it exists for one role only. Putting the name in the access token: a token cannot be changed, and a renamed account would keep its old name until it expired. Material icons from a font service: the icons are inline SVG, on the phone bar only. A static `<title>` per page from the page itself: it would repeat the app's name in every component.

## Adherence status

**D47. Each planned session gets an adherence status: `DONE`, `SHORT` or `MISSED`.** The coach's strip (#73) shows one cell per planned session, and the browser must not compute R5 itself, or the strip and the week's "2 of 5" could disagree. `DONE`: done under R5, with no R9 mark. `SHORT`: done under R5, with at least one R9 mark, a set's or an exercise's. `MISSED`: its date is before today (D44) and it is not done under R5, logged or not. A session today or later that is not done has no status; the page shows it as today or to come. *Approved by the project owner on #116.*

- **Where.** `GET /api/v1/athletes/{athleteId}/adherence` gains `sessions`: every planned session of the plans this coach assigned, in date order, with `plannedSessionId`, `assignmentId`, `week`, `on` and `status` (null when it has none). `tracking` computes the status with the same `AdherenceRule.done` as the weekly counts, so a week's `done` is exactly its `DONE` and `SHORT` sessions.
- **Marks.** `tracking` reads which logs carry an R9 mark from `journal` through its public `ShortSets`, which uses the same computation as the sessions view. It is a read through a public API (boundary 2), and `tracking` already depended on `journal` for its events.
- **Rejected.** The status on `journal`'s sessions view: `journal` would need R5 from `tracking`, which already depends on `journal`, so the modules would form a cycle. A short flag carried by `SessionLogged` and `SessionCorrected`: it needs a migration, and existing logs would need R9 recomputed in SQL.

## Coach notes

**D48. A planned session has an optional title (80 characters) and note (1,000), and a planned exercise an optional note (500).** A program carries the coach's cues, intent and substitutions, not only numbers (#77). The fields live in the plan content, so they are frozen with the version (D6), copied into each athlete's plan, changed for one athlete by a hand edit, and kept by a new version like the rest of the edit (D31, R2).

- **Limits.** A title names a session in a heading ("Heavy lower"), so 80 fits one line at 390 px. 1,000 characters is a few paragraphs of intent and warm-up; 500 is a few cues for one exercise. Longer text answers 400, and the editor stops typing at the limit and shows a count. A blank title or note is stored as none.
- **Storage.** The plan is stored whole as JSON (`program.draft`, `program_version.content`, `athlete_plan_session.content`), so no migration is needed: content saved before the fields existed has none, and reads as a session with no title or note.
- **Display.** The athlete reads the session's title as the page heading, its note above the exercises, and each exercise's note under its name. Notes are shown as text with their line breaks, never as HTML. The coach's version view shows them read-only.
- **Rejected.** A separate notes table: the notes would need their own copy and version rules, which the plan content already has. Markdown: it would need a sanitising renderer, which is a new dependency.

## Decided by trial at the milestone

**T1. Authentication.** Settled by D24: the API issues its own JWTs.

**T2. Managed PostgreSQL.** Cloud SQL, Neon or another, at the cost of a portfolio project that sleeps most of the time. Trial at the deployment milestone (D25).

**T3. Program editor.** Settled by D34: nested reactive forms.

## Left to the user

**U1. What the athlete sees when a version changes mid-week.** Settled by D38: a badge on each moved session.

**U2. Public demo accounts.** Settled by D39: a one-click demo sign-in.

## Open questions

**O1. Token refresh.** Settled by D43: a rotating refresh token.

**O2. Can a session that counts as done at half its sets (R5) still be completed after 72 h (R6)?** Settled by D37: no, the log locks at 72 h.

**O3. "Half of the sets" (R5) for an odd number of sets.** Settled by D36: round up.
