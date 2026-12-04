package uk.co.rajdurbar.api.booking;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BookingRepository {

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
}
