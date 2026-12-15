-- What an athlete did for one planned session of their plan, linked to the version it followed (R2).
create table logged_session (
    id                 uuid primary key,
    athlete_id         uuid        not null references account (id),
    -- One log per planned session: a second one is a correction (R6).
    planned_session_id uuid        not null unique references athlete_plan_session (id),
    program_id         uuid        not null references program (id),
    version_number     int         not null check (version_number > 0),
    planned_on         date        not null,
    -- The sets as done, each with its exercise, load, reps and RPE.
    sets               jsonb       not null,
    logged_at          timestamptz not null,
    -- The last correction. Corrections stop 72 h after logged_at (R6).
    corrected_at       timestamptz
);

create index logged_session_athlete_on on logged_session (athlete_id, planned_on);
