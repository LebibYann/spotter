-- An athlete's max history per exercise (R4). Rows are only inserted; the newest one is the current max.
-- athlete_id and exercise_id carry no foreign key yet: the account and exercise tables arrive in other
-- branches of milestone 2.
create table athlete_max (
    id          bigint generated always as identity primary key,
    athlete_id  uuid          not null,
    exercise_id uuid          not null,
    kg          numeric(6, 2) not null check (kg > 0),
    recorded_on date          not null,
    source      varchar(16)   not null check (source in ('TESTED', 'ESTIMATED'))
);

create index athlete_max_current on athlete_max (athlete_id, exercise_id, recorded_on desc, id desc);
