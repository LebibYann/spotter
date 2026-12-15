-- A program's draft lives on its row; each publication adds a frozen row to program_version (D6).
-- The draft and the versions are stored whole as JSON: they are only ever read and written whole.
create table program (
    id       uuid primary key,
    coach_id uuid         not null,
    name     varchar(100) not null,
    -- The draft's revision. Every change to the draft raises it, so a stale write answers 409.
    revision bigint       not null,
    draft    jsonb        not null
);

create index program_coach_id on program (coach_id);

-- Rows are only inserted (boundary 5).
create table program_version (
    id             uuid primary key,
    program_id     uuid        not null references program (id),
    number         int         not null check (number > 0),
    -- The draft revision this version froze. Unique, so publishing the same draft twice, even at the
    -- same instant, makes one version and answers 409 to the other (D7).
    draft_revision bigint      not null,
    published_at   timestamptz not null,
    content        jsonb       not null,
    unique (program_id, number),
    unique (program_id, draft_revision)
);
