-- Guest emails waiting to be sent (requirements.md 2.3). A row is written in the
-- same transaction as the booking change, then sent by OutboxSender, so an email
-- is never lost when SES is briefly down, and never sent for a change that rolled back.
-- Rows are deleted once sent; ones that keep failing are kept 30 days for a look.
create table email_outbox (
    id           uuid primary key default gen_random_uuid(),
    booking_id   uuid        not null references booking (id) on delete cascade,
    kind         text        not null check (kind in ('REQUEST_RECEIVED', 'CONFIRMED', 'DECLINED', 'CHANGED')),
    to_address   text        not null,
    subject      text        not null,
    body         text        not null,
    created_at   timestamptz not null default now(),
    send_after   timestamptz not null default now(),
    -- Set while one API task is sending it, so two tasks don't both send.
    locked_until timestamptz,
    attempts     int         not null default 0,
    last_error   text,
    failed_at    timestamptz
);
create index email_outbox_due_idx on email_outbox (send_after) where failed_at is null;
