-- Rotating refresh tokens (D43). A family starts at each sign-in; every rotation locks its row, and
-- revoking it refuses every token it holds.
create table refresh_family (
    id         uuid primary key,
    account_id uuid not null references account (id) on delete cascade,
    revoked_at timestamptz
);
create index refresh_family_account on refresh_family (account_id);

-- Only the SHA-256 hash of a token is kept, never the token itself.
create table refresh_token (
    hash       bytea primary key,
    family_id  uuid not null references refresh_family (id) on delete cascade,
    expires_at timestamptz not null,
    rotated_at timestamptz
);
create index refresh_token_family on refresh_token (family_id);
