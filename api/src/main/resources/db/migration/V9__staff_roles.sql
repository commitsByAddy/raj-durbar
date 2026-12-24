-- Two staff logins (requirements.md 2.4, decided 24 Dec 2026): ADMIN and STAFF.
-- One password box; the password tells which login it is.

-- Everyone signs in again once: old sessions have no role.
delete from staff_session;
alter table staff_session add column role text not null check (role in ('ADMIN', 'STAFF'));

-- The Staff password, set by the Admin on the staff screen. The Admin password
-- stays in Secrets Manager (STAFF_PASSWORD_HASH), so no screen can change it.
create table staff_password (
    role          text        primary key check (role = 'STAFF'),
    password_hash text        not null check (password_hash like '$argon2id$%'),
    changed_at    timestamptz not null
);

-- Which login made a change: bookings, content and the Staff password.
-- summary has no guest details (hld.md 3.4): ids and dish or offer names only.
create table staff_activity (
    id         uuid        primary key default gen_random_uuid(),
    at         timestamptz not null default now(),
    role       text        not null check (role in ('ADMIN', 'STAFF')),
    action     text        not null check (length(action) <= 40),
    booking_id uuid        references booking (id) on delete cascade,
    summary    text        not null check (length(summary) <= 200)
);
create index staff_activity_booking_idx on staff_activity (booking_id, at desc);
create index staff_activity_at_idx on staff_activity (at desc);
