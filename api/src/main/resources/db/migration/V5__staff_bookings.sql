-- Staff bookings screen (requirements.md 2.4).

-- Which table the party sits at, e.g. "4" or "10 + 11". Optional; staff fill it in.
alter table booking add column table_label text check (char_length(table_label) <= 20);

-- Online requests stay 1–8 (BookingRules). Staff take larger parties by phone
-- (requirements.md 2.2), so the database allows up to 50.
alter table booking drop constraint booking_party_size_check;
alter table booking add constraint booking_party_size_check check (party_size between 1 and 50);

create index booking_status_idx on booking (status, booking_date);
