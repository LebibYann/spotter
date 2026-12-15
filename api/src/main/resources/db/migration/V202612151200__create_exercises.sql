-- A null coach_id marks a shared exercise, which every user reads and no coach changes.
create table exercise (
    id       uuid primary key,
    name     varchar(100) not null,
    type     varchar(20)  not null check (type in ('WEIGHTED', 'BODYWEIGHT', 'TIMED')),
    coach_id uuid
);

create index exercise_coach_id on exercise (coach_id);

insert into exercise (id, name, type) values
    (gen_random_uuid(), 'Back Squat', 'WEIGHTED'),
    (gen_random_uuid(), 'Front Squat', 'WEIGHTED'),
    (gen_random_uuid(), 'Bench Press', 'WEIGHTED'),
    (gen_random_uuid(), 'Incline Bench Press', 'WEIGHTED'),
    (gen_random_uuid(), 'Overhead Press', 'WEIGHTED'),
    (gen_random_uuid(), 'Deadlift', 'WEIGHTED'),
    (gen_random_uuid(), 'Romanian Deadlift', 'WEIGHTED'),
    (gen_random_uuid(), 'Barbell Row', 'WEIGHTED'),
    (gen_random_uuid(), 'Hip Thrust', 'WEIGHTED'),
    (gen_random_uuid(), 'Walking Lunge', 'WEIGHTED'),
    (gen_random_uuid(), 'Farmer''s Carry', 'WEIGHTED'),
    (gen_random_uuid(), 'Pull-Up', 'BODYWEIGHT'),
    (gen_random_uuid(), 'Chin-Up', 'BODYWEIGHT'),
    (gen_random_uuid(), 'Push-Up', 'BODYWEIGHT'),
    (gen_random_uuid(), 'Dip', 'BODYWEIGHT'),
    (gen_random_uuid(), 'Inverted Row', 'BODYWEIGHT'),
    (gen_random_uuid(), 'Pistol Squat', 'BODYWEIGHT'),
    (gen_random_uuid(), 'Plank', 'TIMED'),
    (gen_random_uuid(), 'Side Plank', 'TIMED'),
    (gen_random_uuid(), 'Wall Sit', 'TIMED'),
    (gen_random_uuid(), 'Dead Hang', 'TIMED');
