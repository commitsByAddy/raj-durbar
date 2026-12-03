package uk.co.rajdurbar.api.hours;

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
}
