-- The seeded accounts of the demo (D39, D41). Only these can be signed in with the demo sign-in, and
-- none of them can be signed in with a password.
alter table account add column demo boolean not null default false;
