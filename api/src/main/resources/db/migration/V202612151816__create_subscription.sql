-- An athlete's request to be coached, and what became of it (D30).
create table subscription (
    id           uuid primary key,
    athlete_id   uuid        not null references account (id),
    coach_id     uuid        not null references account (id),
    status       text        not null check (status in ('PENDING', 'ACTIVE', 'DECLINED', 'ENDED')),
    requested_at timestamptz not null,
    started_at   timestamptz,
    declined_at  timestamptz,
    ended_at     timestamptz
);

-- One coach at a time (D30). The service ends the previous one first; this catches a bug that does not.
create unique index subscription_one_active_per_athlete on subscription (athlete_id) where status = 'ACTIVE';

-- A second pending request to the same coach is refused.
create unique index subscription_one_pending_per_pair on subscription (athlete_id, coach_id) where status = 'PENDING';

-- The coach's list and the count of active athletes against the maximum.
create index subscription_coach_status on subscription (coach_id, status);
