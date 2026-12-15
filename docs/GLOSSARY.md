# Glossary

One word per thing, the same in code, interface copy and commits.

| Term | Code | Definition |
|---|---|---|
| Coach | `Coach` | Creates exercises and programs, invites and follows their athletes. |
| Athlete | `Athlete` | Belongs to exactly one coach. Follows the program and logs what they do. |
| Admin | `Admin` | Manages coach accounts and the shared library. |
| Invitation | `Invitation` | Single-use link, valid 7 days, that creates the athlete account. |
| Exercise | `Exercise` | Shared or coach-specific. Type: weighted, bodyweight or timed. |
| Program | `Program` | Draft, published or archived. Belongs to a coach. |
| Version | `ProgramVersion` | A program's frozen state at publication. Never changed. |
| Cycle | `Cycle` | The set of weeks of a program. |
| Planned session | `PlannedSession` | One session of one week of a version. |
| Planned exercise | `PlannedExercise` | Sets, reps, rest, load type and value. |
| Assignment | `Assignment` | Links a program to an athlete with a start date. |
| Logged session | `LoggedSession` | What the athlete did, linked to a planned session of a specific version. |
| Logged set | `LoggedSet` | Load, reps, RPE, optional video. |
| Max | `Max` | 1RM from a test or an estimate, kept as history. |
| Increment | `LoadIncrement` | Rounding step for loads, 2.5 kg by default. |
| RPE | `rpe` | Rating of perceived exertion, 1 to 10. |
| Check-in | `CheckIn` | The athlete's weekly answers to the coach's questionnaire. |
| Adherence | `Adherence` | Sessions done / sessions planned. |
| Alert | `Alert` | Open or handled, raised by tracking for a coach. |
