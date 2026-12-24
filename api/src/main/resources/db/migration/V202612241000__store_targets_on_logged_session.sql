-- The target each planned exercise had when the athlete logged the session, in the order the session
-- plans them, so a later max never changes it (R3, R9). Null for a log made before targets were stored:
-- the API says the target was not recorded instead of computing one from today's max.
alter table logged_session add column targets jsonb;
