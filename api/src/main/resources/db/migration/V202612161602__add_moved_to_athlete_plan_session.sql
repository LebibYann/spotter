-- Set when publishing a new version replaces the session's first copy (R2), so the athlete sees that it
-- changed (D38). A hand edit clears it. Sessions planned before this column were never marked: their
-- history is not kept.
alter table athlete_plan_session add column moved boolean not null default false;
