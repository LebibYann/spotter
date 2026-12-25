# Business rules

Each rule lives in one module (programs, journal or tracking) and each has unit tests that run without starting Spring. The numbers are defaults the coach can change (D9).

When a rule changes, change this table, the code and the test in the same pull request.

| ID | Rule | Module | Version | Test |
|---|---|---|---|---|
| R1 | **Data ownership.** A coach sees and changes only their own programs, and an athlete's data only while that athlete is subscribed to them (D30) or, from milestone 3, during an open review of that period (D32). An athlete sees only their own data. Outside ownership: 404, through `ResourceNotFound`. | all | V1 | one access test per endpoint |
| R2 | **Versions and per-athlete plans.** Publishing creates the next version. Each athlete's upcoming sessions move to it from the next session not yet logged, except sessions the coach edited by hand for that athlete, which stay as edited and are flagged (D31). A logged session keeps what was planned when it was done. | programs | V1 | `VersionMoveTests`, `AthletePlanTests` |
| R3 | **Loads.** A load in % of max is computed from the athlete's current max, rounded to the increment (2.5 kg). A logged session keeps the target each exercise had when it was logged: a later max does not change it. | programs | V1 | `TargetLoadTests`, `LoggedTargetsTests` |
| R4 | **Estimated max.** After a set of 10 reps or fewer: 1RM = load × (1 + reps / 30) (Epley). The max kept is the latest test, unless the estimate exceeds it. Correcting a log deletes the estimates it produced, then its corrected sets are considered again; tests stay. | journal | V1 | `EstimatedMaxTests` |
| R5 | **Adherence.** Sessions done / sessions planned, per week and per cycle. A session counts as done once half of its sets are logged, rounded up (D36). A logged set has at least one rep: a skipped set, recorded at 0 reps, does not count. It counts what is logged; after the 72 h correction window a log no longer changes (D37). Each planned session also gets a status (D47): `DONE` when done with no R9 mark, `SHORT` when done with at least one R9 mark, `MISSED` when its date is before today and it is not done. A session today or later that is not done has none. A week's done count is its `DONE` and `SHORT` sessions. | tracking | V1 | `AdherenceRuleTests`, `AdherenceTests` |
| R6 | **Correction.** An athlete can correct a session for 72 h after logging it, then it is locked. | journal | V1 | `CorrectionWindowTests` |
| R7 | **Alerts.** Two missed sessions in a week; a check-in not submitted 48 h after its due time; RPE ≥ 9.5 three sessions in a row. | tracking | V2 | to write |
| R8 | **Automatic progression.** If every set of an exercise is done at or below the target RPE, the next planned load goes up one increment. | programs | V3 | to write |
| R9 | **Short set.** A logged set is short when its load is below a target in kg (`LOAD_BELOW_TARGET`), when it has fewer reps than planned (`REPS_MISSING`), or when the plan asks for an RPE and the set's RPE is at least 1 above it (`RPE_ABOVE_PLAN`). The target is the one stored with the log (R3). An exercise has the marks of its sets, plus `REPS_MISSING` when fewer sets were logged than planned. | journal | V1 | `ShortSetTests`, `LoggedTargetsTests` |

## Edge cases to cover

- R1: a coach whose athlete ended the subscription gets 404 on that athlete's data, including sessions logged while subscribed.
- R2: a session edited by hand, then a new version: the edit stays. An edited session already logged keeps the edit.

- R3: an athlete with no max for the exercise. The load cannot be computed; the API says so instead of inventing one. A log made before targets were stored says its % of max target was not recorded; it is not computed from today's max.
- R4: a set of 11 reps produces no estimate. An estimate equal to the max does not replace it. A set with no load (0 kg, such as a bodyweight set) produces no estimate. A log corrected from a typo back to the true load leaves the max from before the typo; a correction that lowers a set lowers its estimate.
- R5: a session with an odd number of sets: 5 sets need 3, 4 sets need 2 (D36). 5 sets recorded with 3 at 0 reps are 2 logged, so not done. A session not due yet counts only once logged. A past session logged below half its sets is missed; today's is not, yet. A session done with fewer sets than planned is short, since its exercise carries `REPS_MISSING` (R9). A future session logged early and done is done.
- R6: at exactly 72 h, the session is locked. A correction keeps the targets stored when the session was logged.
- R9: a skipped set (0 reps) misses reps. A set with no RPE is never marked on RPE. With no target in kg (no max, not recorded, or a plan in RPE), no load is compared. An RPE half a point above plan is not short.
