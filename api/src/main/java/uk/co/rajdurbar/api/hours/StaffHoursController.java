package uk.co.rajdurbar.api.hours;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import uk.co.rajdurbar.api.staff.StaffActivity;
import uk.co.rajdurbar.api.web.Problems;

/**
 * Staff edit the opening hours (requirements.md 2.4). Signed-in staff only
 * ({@code StaffWebConfig} covers {@code /api/staff/**}). Times are "HH:mm", UK time.
 * The public API and the booking rules read the same tables, so a change applies at once.
 * (The website booking form still has its own copy of the hours in web/src/data/site.ts
 * until it reads /api/public/hours and /api/public/special-hours.)
 */
@RestController
public class StaffHoursController {

    private static final Logger log = LoggerFactory.getLogger(StaffHoursController.class);
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    /** Special hours can be set up to a year ahead. */
    static final int MAX_DAYS_AHEAD = 366;
    static final int MAX_NOTE = 200;

    private final HoursRepository hours;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final StaffActivity activity;

    public StaffHoursController(HoursRepository hours, JdbcClient jdbc, Clock clock, StaffActivity activity) {
        this.hours = hours;
        this.jdbc = jdbc;
        this.clock = clock;
        this.activity = activity;
    }

    /**
     * One weekday. {@code open} false means closed all day; then the times are null.
     *
     * @param dayOfWeek 0 = Sunday … 6 = Saturday
     */
    public record Day(Integer dayOfWeek, Boolean open, String opens, String closes, Integer lastOrdersMins) {}

    public record Week(List<Day> days) {}

    /**
     * {@code closed} true: closed all day, and the times are left out. When
     * {@code closed} is missing, the day is closed only if both times are missing.
     */
    public record SpecialRequest(Boolean closed, String opens, String closes, String note) {}

    public record Special(String date, boolean closed, String opens, String closes, String note) {

        static Special of(SpecialHours h) {
            return new Special(h.day().toString(), h.closed(), format(h.opens()), format(h.closes()), h.note());
        }
    }

    /** All 7 days, Sunday first. 200 {@code {"days": [...]}}. */
    @GetMapping("/api/staff/opening-hours")
    public Week week() {
        Map<Integer, OpeningHours> byDay = new LinkedHashMap<>();
        for (OpeningHours h : hours.findAll()) {
            byDay.put(h.dayOfWeek(), h);
        }
        List<Day> days = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            OpeningHours h = byDay.get(d);
            days.add(h == null
                    ? new Day(d, false, null, null, null)
                    : new Day(d, true, format(h.opens()), format(h.closes()), h.lastOrdersMins()));
        }
        return new Week(days);
    }

    /** Replaces the weekly hours. The body has each of the 7 days once. 200 with the stored week. */
    @PutMapping("/api/staff/opening-hours")
    public ResponseEntity<?> replaceWeek(@RequestBody Week body) {
        Map<String, String> errors = new LinkedHashMap<>();
        List<OpeningHours> open = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        List<Day> days = body == null || body.days() == null ? List.of() : body.days();
        for (Day d : days) {
            if (d == null || d.dayOfWeek() == null || d.dayOfWeek() < 0 || d.dayOfWeek() > 6 || !seen.add(d.dayOfWeek())) {
                errors.put("days", "Send each day of the week once.");
                continue;
            }
            if (!Boolean.TRUE.equals(d.open())) {
                continue;
            }
            String key = "days." + d.dayOfWeek();
            LocalTime opens = parseTime(d.opens());
            LocalTime closes = parseTime(d.closes());
            int lastOrders = d.lastOrdersMins() == null ? 30 : d.lastOrdersMins();
            if (opens == null || closes == null) {
                errors.put(key, "Please give an opening and a closing time.");
            } else if (!closes.isAfter(opens)) {
                errors.put(key, "The closing time must be after the opening time.");
            } else if (lastOrders < 0 || lastOrders > 120) {
                errors.put(key, "Last orders must be 0 to 120 minutes before closing.");
            } else {
                open.add(new OpeningHours(d.dayOfWeek(), opens, closes, lastOrders));
            }
        }
        if (seen.size() != 7) {
            errors.putIfAbsent("days", "Send each day of the week once.");
        }
        if (!errors.isEmpty()) {
            return Problems.fields(errors);
        }
        hours.replaceWeek(open);
        log.info("Weekly opening hours changed: open {} days", open.size());
        activity.record("HOURS", null, "Weekly hours changed: open " + open.size() + " days");
        return ResponseEntity.ok(week());
    }

    /** Special hours from today on (at most a year). 200 {@code {"specialHours": [...]}}. */
    @GetMapping("/api/staff/special-hours")
    public Map<String, List<Special>> special() {
        LocalDate today = LocalDate.now(clock);
        return Map.of("specialHours",
                hours.special(today, today.plusDays(MAX_DAYS_AHEAD)).stream().map(Special::of).toList());
    }

    /**
     * Adds or replaces the special hours of one date. The date is the key, so a
     * repeat is safe. 200 with the stored special hours.
     */
    @PutMapping("/api/staff/special-hours/{date}")
    public ResponseEntity<?> putSpecial(@PathVariable String date, @RequestBody SpecialRequest body) {
        Map<String, String> errors = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(clock);
        LocalDate day = parseDate(date);
        if (day == null) {
            errors.put("date", "Please choose a day.");
        } else if (day.isBefore(today) || day.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            errors.put("date", "Choose a day from today to a year ahead.");
        }
        // A body with times but no "closed" is an open day. Do not close the restaurant by mistake.
        boolean closed = body == null || (body.closed() == null
                ? body.opens() == null && body.closes() == null
                : body.closed());
        LocalTime opens = null;
        LocalTime closes = null;
        if (!closed) {
            opens = parseTime(body.opens());
            closes = parseTime(body.closes());
            if (opens == null) {
                errors.put("opens", "Please give an opening time.");
            }
            if (closes == null) {
                errors.put("closes", "Please give a closing time.");
            } else if (opens != null && !closes.isAfter(opens)) {
                errors.put("closes", "The closing time must be after the opening time.");
            }
        }
        String note = body == null || body.note() == null || body.note().isBlank() ? null : body.note().strip();
        if (note != null && note.length() > MAX_NOTE) {
            errors.put("note", "Please keep the note under " + MAX_NOTE + " characters.");
        }
        if (!errors.isEmpty()) {
            return Problems.fields(errors);
        }
        SpecialHours h = new SpecialHours(day, opens, closes, note);
        hours.putSpecial(h);
        log.info("Special hours set for {}: {}", day, closed ? "closed" : opens + "-" + closes);
        activity.record("HOURS", null, "Special day " + day + ": " + (closed ? "closed" : format(opens) + "-" + format(closes)));
        // Staff must know about guests who already booked that day: the
        // bookings stay, and nobody tells the guests automatically.
        int booked = jdbc.sql("""
                select count(*) from booking
                where booking_date = :day and status in ('PENDING', 'CONFIRMED')
                  and (:closed or booking_time < :opens or booking_time >= :closes)""")
                .param("day", day).param("closed", closed)
                .param("opens", closed ? java.time.LocalTime.MIDNIGHT : opens)
                .param("closes", closed ? java.time.LocalTime.MIDNIGHT : closes)
                .query(Integer.class).single();
        return ResponseEntity.ok(Map.of("specialHours", Special.of(h), "bookingsOutsideHours", booked));
    }

    /** 204, or 404 if the date has no special hours. */
    @DeleteMapping("/api/staff/special-hours/{date}")
    public ResponseEntity<?> deleteSpecial(@PathVariable String date) {
        LocalDate day = parseDate(date);
        if (day == null || !hours.deleteSpecial(day)) {
            return Problems.notFound("That day has no special hours.");
        }
        log.info("Special hours removed for {}", day);
        activity.record("HOURS", null, "Special day " + day + " removed");
        return ResponseEntity.noContent().build();
    }

    static String format(LocalTime t) {
        return t == null ? null : t.format(HH_MM);
    }

    private static LocalTime parseTime(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(s.strip(), HH_MM);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static LocalDate parseDate(String s) {
        try {
            return s == null ? null : LocalDate.parse(s.strip());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
