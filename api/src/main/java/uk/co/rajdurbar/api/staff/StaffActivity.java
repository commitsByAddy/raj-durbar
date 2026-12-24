package uk.co.rajdurbar.api.staff;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Which login made a change (requirements.md 2.4): bookings, the menu, hours,
 * offers and the Staff password. Never put guest details in {@code summary}
 * (hld.md 3.4): ids, dates, and dish or offer names only.
 */
@Repository
public class StaffActivity {

    /** The most recent entries the history shows. */
    public static final int MAX_LIST = 200;

    public record Entry(UUID id, OffsetDateTime at, String role, String action, UUID bookingId, String summary) {}

    private final JdbcClient jdbc;

    public StaffActivity(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Records a change by the login of the current request. */
    public void record(String action, UUID bookingId, String summary) {
        record(StaffRole.current(), action, bookingId, summary);
    }

    public void record(StaffRole role, String action, UUID bookingId, String summary) {
        jdbc.sql("""
                insert into staff_activity (role, action, booking_id, summary)
                values (:role, :action, :booking, :summary)""")
                .param("role", role.name())
                .param("action", action)
                .param("booking", bookingId)
                .param("summary", summary.length() > 200 ? summary.substring(0, 200) : summary)
                .update();
    }

    /** The newest entries first, at most {@code limit} (1 to {@link #MAX_LIST}). */
    public List<Entry> recent(int limit) {
        return jdbc.sql("""
                select id, at, role, action, booking_id, summary from staff_activity
                order by at desc, id limit :limit""")
                .param("limit", Math.max(1, Math.min(limit, MAX_LIST)))
                .query(Entry.class).list();
    }

    /** The last change of each booking in {@code ids}. */
    public Map<UUID, Entry> lastForBookings(Collection<UUID> ids) {
        Map<UUID, Entry> out = new HashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        jdbc.sql("""
                select distinct on (booking_id) id, at, role, action, booking_id, summary
                from staff_activity where booking_id in (:ids)
                order by booking_id, at desc, id""")
                .param("ids", ids)
                .query(Entry.class).list()
                .forEach(e -> out.put(e.bookingId(), e));
        return out;
    }
}
