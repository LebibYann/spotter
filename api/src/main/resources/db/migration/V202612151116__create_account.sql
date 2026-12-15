-- Every user signs in through one table, whatever their role.
CREATE TABLE account (
    id            uuid PRIMARY KEY,
    -- Stored in lower case, so the unique constraint ignores letter case.
    email         text NOT NULL UNIQUE CHECK (email = lower(email)),
    password_hash text NOT NULL,
    name          text NOT NULL,
    role          text NOT NULL CHECK (role IN ('COACH', 'ATHLETE', 'ADMIN')),
    -- The coach an athlete belongs to (D5). Invitations fill it; it stays empty for other roles.
    coach_id      uuid REFERENCES account (id)
);
