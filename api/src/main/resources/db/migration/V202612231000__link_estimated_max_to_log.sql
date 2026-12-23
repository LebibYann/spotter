-- An estimated max remembers the log that produced it, so a correction replaces that log's estimates (R4, R6).
-- Estimates recorded before this migration have no log: a correction leaves them alone. A tested max never has one.
-- No foreign key, like the rest of athlete_max.
alter table athlete_max
    add column logged_session_id uuid,
    add constraint athlete_max_log_only_estimated check (logged_session_id is null or source = 'ESTIMATED');

create index athlete_max_logged_session on athlete_max (logged_session_id);
