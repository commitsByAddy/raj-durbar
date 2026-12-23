-- Days with hours that are not the usual weekly hours (requirements.md 2.4),
-- for example Christmas Day closed, or New Year's Eve open late.
-- opens and closes are null on a closed day. Bookings use these hours first.
create table special_hours (
    day    date primary key,
    opens  time,
    closes time,
    note   text check (note is null or length(note) <= 200),
    check ((opens is null and closes is null) or (opens is not null and closes is not null and closes > opens))
);
