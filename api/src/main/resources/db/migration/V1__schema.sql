-- Raj Durbar schema. Shaped to match what the website shows (web/src/data),
-- so staff edits flow to the site without translation. See docs/hld.md 3.4.

-- Day 0 = Sunday … 6 = Saturday, the same numbering the website uses.
create table opening_hours (
    day_of_week      smallint primary key check (day_of_week between 0 and 6),
    opens            time     not null,
    closes           time     not null,
    last_orders_mins smallint not null default 30 check (last_orders_mins between 0 and 120),
    check (closes > opens)
);

create table menu_section (
    id          uuid primary key default gen_random_uuid(),
    slug        text not null unique check (slug ~ '^[a-z0-9-]+$'),  -- anchor on /menu, e.g. "veg-starters"
    name        text not null,
    short_label text not null,  -- chip/tab label
    blurb       text,
    price_strip text,           -- e.g. "Vegetarian £8.95 · Chicken £10.95"
    sort_order  int  not null
);

create table menu_item (
    id          uuid primary key default gen_random_uuid(),
    section_id  uuid not null references menu_section (id) on delete cascade,
    name        text not null,
    description text,
    price       numeric(6, 2) check (price >= 0),  -- null when the section's price strip applies
    spice       text check (spice in ('Medium', 'Hot', 'Very hot')),
    chefs_pick  boolean not null default false,
    allergens   text    not null default 'Ask staff about allergens',
    visible     boolean not null default true,
    sort_order  int     not null
);
create index menu_item_section_idx on menu_item (section_id, sort_order);

create table offer (
    id         uuid primary key default gen_random_uuid(),
    badge      text not null,   -- e.g. "Every day", "This week · eating in"
    title      text not null,
    body       text not null,
    style      text not null default 'outline' check (style in ('accent', 'outline')),
    terms      text,
    starts_on  date,            -- null = no start limit
    ends_on    date,            -- null = no end limit
    sort_order int  not null default 0,
    check (ends_on is null or starts_on is null or ends_on >= starts_on)
);

create table booking (
    id            uuid primary key default gen_random_uuid(),
    booking_date  date     not null,
    booking_time  time     not null,
    party_size    smallint not null check (party_size between 1 and 8),
    status        text     not null default 'PENDING'
                  check (status in ('PENDING', 'CONFIRMED', 'DECLINED', 'CANCELLED', 'NO_SHOW')),
    -- Guest details are blanked 12 months after the booking date (GDPR job).
    guest_name    text,
    guest_email   text,
    guest_phone   text,
    notes         text,
    source        text     not null default 'WEB' check (source in ('WEB', 'STAFF')),
    created_at    timestamptz not null default now(),
    anonymised_at timestamptz,
    check (anonymised_at is not null or (guest_name is not null and guest_phone is not null))
);
create index booking_date_idx on booking (booking_date, booking_time);
create index booking_anonymise_idx on booking (booking_date) where anonymised_at is null;

-- app_user gets read/write on new tables through default privileges
-- (db/bootstrap-roles.sql), which would include Flyway's own history table.
-- Take that one back. Skipped where app_user doesn't exist (local, tests).
do $$
begin
    if exists (select 1 from pg_roles where rolname = 'app_user') then
        revoke all on flyway_schema_history from app_user;
    end if;
end
$$;
