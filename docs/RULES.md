# Business rules

Each rule lives in one module (programs, journal or tracking) and each has unit tests that run without starting Spring. The numbers are defaults the coach can change (D9).

When a rule changes, change this table, the code and the test in the same pull request.

| ID | Rule | Module | Version | Test |
|---|---|---|---|---|
| R1 | **Data ownership.** A coach sees and changes only their own athletes and programs. An athlete sees only their own data. Outside ownership: 404, through `ResourceNotFound`. | all | V1 | one access test per endpoint |
| R2 | **Versions.** Publishing creates the next version, applied from the next session. A logged session stays linked to its version. | programs | V1 | to write |
| R3 | **Loads.** A load in % of max is computed from the athlete's current max, rounded to the increment (2.5 kg). | programs | V1 | to write |
| R4 | **Estimated max.** After a set of 10 reps or fewer: 1RM = load × (1 + reps / 30) (Epley). The max kept is the latest test, unless the estimate exceeds it. | journal | V1 | `EstimatedMaxTests` |
| R5 | **Adherence.** Sessions done / sessions planned, per week and per cycle. A session counts as done once half of its sets are logged. | tracking | V1 | to write |
| R6 | **Correction.** An athlete can correct a session for 72 h, then it is locked. | journal | V1 | to write |
| R7 | **Alerts.** Two missed sessions in a week; a check-in not submitted 48 h after its due time; RPE ≥ 9.5 three sessions in a row. | tracking | V2 | to write |
| R8 | **Automatic progression.** If every set of an exercise is done at or below the target RPE, the next planned load goes up one increment. | programs | V3 | to write |

## Edge cases to cover

- R3: an athlete with no max for the exercise. The load cannot be computed; the API says so instead of inventing one.
- R4: a set of 11 reps produces no estimate. An estimate equal to the max does not replace it.
- R5: a session with an odd number of sets (5 sets: do 2 or 3 suffice?). See O3.
- R6: at exactly 72 h, the session is locked.
