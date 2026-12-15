-- A program assigned to an athlete from a date. Each assignment copies a version's sessions into the
-- athlete's own plan, which follows new versions (D31, R2).
create table assignment (
    id          uuid primary key,
    program_id  uuid        not null references program (id),
    coach_id    uuid        not null references account (id),
    athlete_id  uuid        not null references account (id),
    start_on    date        not null,
    -- The day a later assignment takes over. Null while this is the athlete's current assignment.
    end_on      date,
    -- When the subscription ended. The athlete keeps the plan, but it no longer follows new versions.
    detached_at timestamptz,
    assigned_at timestamptz not null
);

-- At most one current assignment per athlete. The service ends the previous one first; this catches
-- two assignments made at the same time.
create unique index assignment_one_current_per_athlete on assignment (athlete_id) where end_on is null;

create index assignment_program_id on assignment (program_id);

-- One planned session of an athlete's plan: a copy of a version's session, or a hand edit of one.
create table athlete_plan_session (
    id             uuid primary key,
    assignment_id  uuid  not null references assignment (id),
    athlete_id     uuid  not null references account (id),
    program_id     uuid  not null references program (id),
    version_number int   not null check (version_number > 0),
    week_number    int   not null check (week_number > 0),
    session_number int   not null check (session_number > 0),
    planned_on     date  not null,
    content        jsonb not null,
    -- Set when the athlete logs the session: it keeps what was planned (R2).
    logged_at      timestamptz,
    -- Set when the coach edits the session for this athlete alone: it stays as edited (D31).
    edited_at      timestamptz,
    unique (assignment_id, week_number, session_number)
);

create index athlete_plan_session_athlete_on on athlete_plan_session (athlete_id, planned_on);
