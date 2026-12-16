-- What tracking keeps of each logged session to compute adherence (R5): sets logged against sets
-- planned. A correction within 72 h replaces sets_logged (R6, D37).
create table tracked_session (
    planned_session_id uuid primary key references logged_session (planned_session_id),
    athlete_id         uuid not null references account (id),
    sets_logged        int  not null check (sets_logged >= 0),
    sets_planned       int  not null check (sets_planned >= 0)
);

create index tracked_session_athlete on tracked_session (athlete_id);
