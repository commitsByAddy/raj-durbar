-- Staff sign-in sessions (hld.md 3.4, 4). One shared login, so no user column.
-- id is the SHA-256 of the cookie value: someone who can read this table
-- still can't use a row as a cookie.
-- password_tag identifies the password hash the session was signed in with;
-- changing the password (when someone leaves) signs every device out.
create table staff_session (
    id           text        primary key,
    password_tag text        not null,
    created_at   timestamptz not null,
    last_seen_at timestamptz not null,
    expires_at   timestamptz not null
);
create index staff_session_expires_idx on staff_session (expires_at);
