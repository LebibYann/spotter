-- A coach who never saved either has no row: the API reads the defaults, so sign-up writes nothing here.
create table coach_profile (
    coach_id uuid primary key references account (id),
    bio      text   not null,
    -- Kept as typed, matched without letter case.
    sports   text[] not null
);

create table coach_settings (
    coach_id                 uuid primary key references account (id),
    -- Null means no limit.
    max_athletes             integer check (max_athletes >= 1),
    auto_accept              boolean not null,
    accepts_subscriptions    boolean not null,
    -- Only stored at milestone 2; reviews come at milestone 3 (D32).
    accepts_external_reviews boolean not null
);
