package uk.co.rajdurbar.api.hours;

import java.time.LocalDate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class HoursRepository {

    private final JdbcClient jdbc;

    public HoursRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<OpeningHours> findAll() {
        return jdbc.sql("""
                select day_of_week, opens, closes, last_orders_mins
                from opening_hours order by day_of_week""")
                .query(OpeningHours.class)
                .list();
    }

    public Optional<OpeningHours> forDay(int dayOfWeek) {
        return jdbc.sql("""
                select day_of_week, opens, closes, last_orders_mins
                from opening_hours where day_of_week = ?""")
                .param(dayOfWeek)
                .query(OpeningHours.class)
                .optional();
    }

    /**
     * The hours of one date: the special hours for that date if there are any,
     * otherwise the usual hours of its weekday. Empty when closed.
     * Bookings (public and staff) use this.
     */
    public Optional<OpeningHours> forDate(LocalDate date) {
        int dayNumber = OpeningHours.dayNumber(date.getDayOfWeek());
        Optional<OpeningHours> weekly = forDay(dayNumber);
        Optional<SpecialHours> special = special(date);
        if (special.isEmpty()) {
            return weekly;
        }
        if (special.get().closed()) {
            return Optional.empty();
        }
        int lastOrders = weekly.map(OpeningHours::lastOrdersMins).orElse(30);
        return Optional.of(new OpeningHours(dayNumber, special.get().opens(), special.get().closes(), lastOrders));
    }

    public Optional<SpecialHours> special(LocalDate date) {
        return jdbc.sql("select day, opens, closes, note from special_hours where day = ?")
                .param(date)
                .query(SpecialHours.class)
                .optional();
    }

    /** Special hours from {@code from} to {@code to}, in date order. */
    public List<SpecialHours> special(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                select day, opens, closes, note from special_hours
                where day between :from and :to order by day""")
                .param("from", from)
                .param("to", to)
                .query(SpecialHours.class)
                .list();
    }

    /** Replaces the weekly hours. A weekday that is not in {@code days} is closed. */
    @Transactional
    public void replaceWeek(List<OpeningHours> days) {
        jdbc.sql("delete from opening_hours").update();
        for (OpeningHours d : days) {
            jdbc.sql("""
                    insert into opening_hours (day_of_week, opens, closes, last_orders_mins)
                    values (:day, :opens, :closes, :lastOrders)""")
                    .param("day", d.dayOfWeek())
                    .param("opens", d.opens())
                    .param("closes", d.closes())
                    .param("lastOrders", d.lastOrdersMins())
                    .update();
        }
    }

    /** Adds or replaces the special hours of one date. */
    public void putSpecial(SpecialHours h) {
        jdbc.sql("""
                insert into special_hours (day, opens, closes, note) values (:day, :opens, :closes, :note)
                on conflict (day) do update set opens = excluded.opens, closes = excluded.closes, note = excluded.note""")
                .param("day", h.day())
                .param("opens", h.opens())
                .param("closes", h.closes())
                .param("note", h.note())
                .update();
    }

    /** False if the date had no special hours. */
    public boolean deleteSpecial(LocalDate day) {
        return jdbc.sql("delete from special_hours where day = ?").param(day).update() > 0;
    }
}
