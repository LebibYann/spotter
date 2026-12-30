# Glossary

One word per thing, the same in code, interface copy and commits.

| Term | Code | Definition |
|---|---|---|
| Coach | `Coach` | Creates exercises and programs, accepts subscriptions and follows their athletes. |
| Athlete | `Athlete` | Has at most one coach at a time, or none. Follows a plan and logs what they do. |
| Admin | `Admin` | Manages coach accounts and the shared library. |
| Demo account | `DemoAccounts` | A seeded account every visitor of the demo shares. Signed in with one click, never with a password. |
| Coach profile | `CoachProfile` | A coach's public entry in the directory: name, sports, bio, and what requests they take. |
| Coach settings | `CoachSettings` | Maximum number of athletes, auto-accept, whether they take review requests from athletes they do not coach. |
| Subscription | `Subscription` | An athlete's request to be coached: pending, active, declined or ended. |
| Review | `Review` | A coach's one-off look at a period of an athlete's log, with feedback and suggested changes. |
| Suggested change | `SuggestedChange` | A change a reviewing coach proposes to one upcoming session; the athlete accepts or rejects it. |
| Exercise | `Exercise` | Shared or coach-specific. Type: weighted, bodyweight or timed. |
| Note | `note` | The coach's free text for the athlete on a planned session or exercise, shown as text (D48). |
| Program | `Program` | Draft, published or archived. Belongs to a coach. |
| Version | `ProgramVersion` | A program's frozen state at publication. Never changed. |
| Cycle | `Cycle` | The set of weeks of a program. |
| Planned session | `PlannedSession` | One session of one week of a version, with an optional title and note from the coach (D48). |
| Planned exercise | `PlannedExercise` | Sets, reps, rest, load type and value, and an optional note from the coach (D48). |
| Assignment | `Assignment` | Copies a program version into an athlete's plan from a start date. |
| Athlete plan | `AthletePlan` | An athlete's own copy of the planned sessions, which their coach can edit for them alone. |
| Logged session | `LoggedSession` | What the athlete did, linked to a planned session of a specific version. |
| Logged set | `LoggedSet` | Load, reps, RPE, optional video. |
| Target | `Target` | The load to aim for on a planned exercise: kg, an RPE, or none when the max is missing (R3). Stored with the log. |
| Short set | `ShortSet` | A logged set below its target in kg, short of the planned reps, or at least 1 RPE above plan (R9). |
| Max | `Max` | 1RM from a test or an estimate, kept as history. |
| Increment | `LoadIncrement` | Rounding step for loads, 2.5 kg by default. |
| RPE | `rpe` | Rating of perceived exertion, 1 to 10. |
| Check-in | `CheckIn` | The athlete's weekly answers to the coach's questionnaire. |
| Adherence | `Adherence` | Sessions done / sessions planned. |
| Adherence status | `Status` | One planned session's outcome: done, short or missed. None for a session today or later that is not done (D47). |
| Alert | `Alert` | Open or handled, raised by tracking for a coach. |
