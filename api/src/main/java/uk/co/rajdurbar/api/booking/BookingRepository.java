package uk.co.rajdurbar.api.booking;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BookingRepository {

    private static final String COLUMNS = """
            id, booking_date, booking_time, party_size, status, guest_name, guest_email, guest_phone, notes,
            table_label, source, created_at, anonymised_at""";

    /** A booking as stored. Guest fields are null once anonymised. */
    public record Row(UUID id, LocalDate bookingDate, LocalTime bookingTime, int partySize, String status,
            String guestName, String guestEmail, String guestPhone, String notes, String tableLabel, String source,
            OffsetDateTime createdAt, OffsetDateTime anonymisedAt) {}

    private final JdbcClient jdbc;

    public BookingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Saves a web booking request as PENDING and returns its id. */
    public UUID insertPending(BookingRules.Valid b) {
        return jdbc.sql("""
                insert into booking (booking_date, booking_time, party_size, guest_name, guest_email, guest_phone,
                                     notes, source)
                values (:date, :time, :party, :name, :email, :phone, :notes, 'WEB')
                returning id""")
                .param("date", b.date())
                .param("time", b.time())
                .param("party", b.partySize())
                .param("name", b.name())
                .param("email", b.email())
                .param("phone", b.phone())
                .param("notes", b.notes())
                .query(UUID.class)
                .single();
    }

    /** Saves a booking staff took (phone, walk-in): already CONFIRMED. */
    public UUID insertStaff(StaffBookingRules.Valid b) {
        return jdbc.sql("""
                insert into booking (booking_date, booking_time, party_size, guest_name, guest_email, guest_phone,
                                     notes, table_label, status, source)
                values (:date, :time, :party, :name, :email, :phone, :notes, :table, 'CONFIRMED', 'STAFF')
                returning id""")
                .param("date", b.date())
                .param("time", b.time())
                .param("party", b.partySize())
                .param("name", b.name())
                .param("email", b.email())
                .param("phone", b.phone())
                .param("notes", b.notes())
                .param("table", b.table())
                .query(UUID.class)
                .single();
    }

    public Optional<Row> find(UUID id) {
        return jdbc.sql("select " + COLUMNS + " from booking where id = :id")
                .param("id", id)
                .query(Row.class)
                .optional();
    }

    /** One day's bookings in time order, optionally only one status. */
    public List<Row> forDay(LocalDate date, BookingStatus status) {
        return jdbc.sql("select " + COLUMNS + """
                 from booking
                where booking_date = :date and (cast(:status as text) is null or status = :status)
                order by booking_time, created_at""")
                .param("date", date)
                .param("status", status == null ? null : status.name())
                .query(Row.class)
                .list();
    }

    /** Bookings from {@code from} onwards in date and time order, optionally only one status. */
    public List<Row> from(LocalDate from, BookingStatus status) {
        return jdbc.sql("select " + COLUMNS + """
                 from booking
                where booking_date >= :from and (cast(:status as text) is null or status = :status)
                order by booking_date, booking_time, created_at""")
                .param("from", from)
                .param("status", status == null ? null : status.name())
                .query(Row.class)
                .list();
    }

    /**
     * Saves staff changes. Only touches a booking that still has its guest details
     * and the status it was read with, so two devices can't both change the same
     * booking's status from one starting point. Returns whether it was saved.
     */
    public boolean update(UUID id, BookingStatus expectedStatus, StaffBookingRules.Valid b, BookingStatus status) {
        return jdbc.sql("""
                update booking
                   set booking_date = :date, booking_time = :time, party_size = :party, guest_name = :name,
                       guest_email = :email, guest_phone = :phone, notes = :notes, table_label = :table,
                       status = :status
                 where id = :id and status = :expected and anonymised_at is null""")
                .param("id", id)
                .param("expected", expectedStatus.name())
                .param("date", b.date())
                .param("time", b.time())
                .param("party", b.partySize())
                .param("name", b.name())
                .param("email", b.email())
                .param("phone", b.phone())
                .param("notes", b.notes())
                .param("table", b.table())
                .param("status", status.name())
                .update() == 1;
    }
}
