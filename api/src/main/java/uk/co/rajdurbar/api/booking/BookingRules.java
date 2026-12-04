package uk.co.rajdurbar.api.booking;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import uk.co.rajdurbar.api.hours.HoursRepository;
import uk.co.rajdurbar.api.hours.OpeningHours;

/**
 * Server-side booking rules (requirements 2.2). Mirrors web/src/lib/booking.ts;
 * the messages are the same so the form can show them next to each field.
 */
@Component
public class BookingRules {

    static final int MIN_NOTICE_MIN = 60;
    static final int SLOT_STEP_MIN = 30;
    static final int LAST_TABLE_BEFORE_CLOSE_MIN = 60;
    static final int MIN_GUESTS = 1;
    static final int MAX_GUESTS = 8;
    static final int MAX_NAME = 100;
    static final int MAX_EMAIL = 254;
    static final int MAX_NOTES = 500;

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PHONE_CHARS = Pattern.compile("^[\\d\\s()+-]+$");
    private static final Pattern TIME = Pattern.compile("^\\d{2}:\\d{2}$");

    private final HoursRepository hours;
    private final Clock clock;

    public BookingRules(HoursRepository hours, Clock clock) {
        this.hours = hours;
        this.clock = clock;
    }

    /** A request that passed every check. */
    public record Valid(LocalDate date, LocalTime time, int partySize, String name, String email, String phone,
            String notes) {}

    /** Either {@code valid} or a non-empty {@code errors} map (field → message). */
    public record Result(Valid valid, Map<String, String> errors) {
        public boolean ok() {
            return errors.isEmpty();
        }
    }

    public Result check(BookingRequest r) {
        Map<String, String> errors = new LinkedHashMap<>();

        LocalDate date = parseDate(r.date());
        Optional<OpeningHours> day = date == null ? Optional.empty()
                : hours.forDay(OpeningHours.dayNumber(date.getDayOfWeek()));
        LocalDateTime now = LocalDateTime.now(clock);

        // Same as the website: a day with no bookable slot left is a date problem, not a time one.
        if (date == null || date.isBefore(now.toLocalDate()) || day.isEmpty() || !hasSlotLeft(date, day.get(), now)) {
            errors.put("date", "Please choose a day we have tables for.");
        }

        LocalTime time = null;
        if (r.time() == null || r.time().isBlank()) {
            errors.put("time", "Please choose a time for your booking.");
        } else {
            time = parseTime(r.time());
            if (time == null) {
                errors.put("time", "Please choose a time for your booking.");
            } else if (date != null && day.isPresent() && !errors.containsKey("date")
                    && !isBookableSlot(date, time, day.get(), now)) {
                errors.put("time", "That time is no longer available. Please choose another.");
            }
        }

        Integer party = r.partySize();
        if (party == null || party < MIN_GUESTS || party > MAX_GUESTS) {
            errors.put("partySize", "We take online bookings for 1 to 8 guests. For 9 or more, please call us.");
        }

        String name = trim(r.name());
        if (name.isEmpty()) {
            errors.put("name", "Please enter your name.");
        } else if (name.length() > MAX_NAME) {
            errors.put("name", "Please keep your name under 100 characters.");
        }

        String email = trim(r.email());
        if (email.isEmpty()) {
            errors.put("email", "Please enter your email address, so we can confirm your table.");
        } else if (email.length() > MAX_EMAIL || !EMAIL.matcher(email).matches()) {
            errors.put("email", "Please check your email address, for example name@example.com.");
        }

        String phone = trim(r.phone());
        long digits = phone.chars().filter(Character::isDigit).count();
        if (phone.isEmpty()) {
            errors.put("phone", "Please enter your phone number.");
        } else if (!PHONE_CHARS.matcher(phone).matches() || digits < 10 || digits > 13) {
            errors.put("phone", "Please check your phone number, for example 07700 900123.");
        }

        String notes = trim(r.notes());
        if (notes.length() > MAX_NOTES) {
            errors.put("notes", "Please keep this under 500 characters.");
        }

        if (!errors.isEmpty()) {
            return new Result(null, Map.copyOf(errors));
        }
        return new Result(new Valid(date, time, party, name, email, phone, notes.isEmpty() ? null : notes), Map.of());
    }

    /** Whether the day's last slot (lastTable, rounded down to the 30-minute grid) is still bookable. */
    static boolean hasSlotLeft(LocalDate date, OpeningHours day, LocalDateTime now) {
        LocalTime lastTable = day.closes().minusMinutes(LAST_TABLE_BEFORE_CLOSE_MIN);
        return isBookableSlot(date, lastTable.minusMinutes(
                java.time.Duration.between(day.opens(), lastTable).toMinutes() % SLOT_STEP_MIN), day, now);
    }

    /** 30-minute steps from opening, last one an hour before closing, at least an hour from now. */
    static boolean isBookableSlot(LocalDate date, LocalTime time, OpeningHours day, LocalDateTime now) {
        LocalTime lastTable = day.closes().minusMinutes(LAST_TABLE_BEFORE_CLOSE_MIN);
        if (time.isBefore(day.opens()) || time.isAfter(lastTable)) {
            return false;
        }
        long minutesFromOpening = java.time.Duration.between(day.opens(), time).toMinutes();
        if (minutesFromOpening % SLOT_STEP_MIN != 0 || time.getSecond() != 0) {
            return false;
        }
        return !LocalDateTime.of(date, time).isBefore(now.plusMinutes(MIN_NOTICE_MIN));
    }

    private static LocalDate parseDate(String s) {
        if (s == null) {
            return null;
        }
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static LocalTime parseTime(String s) {
        if (!TIME.matcher(s.trim()).matches()) {
            return null;
        }
        try {
            return LocalTime.parse(s.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.strip();
    }
}
