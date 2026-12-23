package uk.co.rajdurbar.api.booking;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import uk.co.rajdurbar.api.hours.HoursRepository;
import uk.co.rajdurbar.api.hours.OpeningHours;

/**
 * Checks for bookings staff add or edit. Looser than the online rules
 * ({@link BookingRules}): staff take walk-ins and same-hour bookings, any
 * time we're open, parties over 8, and phone bookings without an email.
 */
@Component
public class StaffBookingRules {

    static final int MAX_GUESTS = 50;
    static final int MAX_TABLE = 20;

    private static final DateTimeFormatter H_MM = DateTimeFormatter.ofPattern("h:mm a");

    private final HoursRepository hours;
    private final Clock clock;

    public StaffBookingRules(HoursRepository hours, Clock clock) {
        this.hours = hours;
        this.clock = clock;
    }

    /** Blank optional fields come back as null. */
    public record Valid(LocalDate date, LocalTime time, int partySize, String name, String email, String phone,
            String notes, String table) {}

    public record Result(Valid valid, Map<String, String> errors) {
        public boolean ok() {
            return errors.isEmpty();
        }
    }

    /**
     * @param b the booking as it would be saved (for an edit, the stored values with the changes applied)
     * @param storedDate the date it has now, or null for a new booking; an unchanged date may be in the past,
     *     so staff can still fix the notes on last night's booking
     */
    public Result check(StaffBookingRequest b, LocalDate storedDate) {
        return check(b, storedDate, null);
    }

    /**
     * As {@link #check(StaffBookingRequest, LocalDate)}. When the date and the
     * time are the same as {@code storedDate} and {@code storedTime}, the opening
     * hours are not checked: staff can still edit the notes or table of a booking
     * on a day that was closed after the booking was made.
     */
    public Result check(StaffBookingRequest b, LocalDate storedDate, LocalTime storedTime) {
        Map<String, String> errors = new LinkedHashMap<>();

        LocalDate date = parseDate(b.date());
        LocalDate today = LocalDate.now(clock);
        if (date == null) {
            errors.put("date", "Please choose a day.");
        } else if (date.isBefore(today) && !date.equals(storedDate)) {
            errors.put("date", "That day has passed. Please choose today or later.");
        }

        LocalTime time = parseTime(b.time());
        if (time == null) {
            errors.put("time", "Please choose a time.");
        } else if (date != null && !(date.equals(storedDate) && time.equals(storedTime))) {
            Optional<OpeningHours> day = hours.forDate(date);
            if (day.isEmpty()) {
                errors.put("date", "We're closed that day.");
            } else if (time.isBefore(day.get().opens()) || !time.isBefore(day.get().closes())) {
                errors.put("time", "We're open " + format(day.get().opens()) + " to " + format(day.get().closes())
                        + " that day.");
            }
        }

        Integer party = b.partySize();
        if (party == null || party < 1 || party > MAX_GUESTS) {
            errors.put("partySize", "Please enter 1 to " + MAX_GUESTS + " guests.");
        }

        String name = trim(b.name());
        if (name.isEmpty()) {
            errors.put("name", "Please enter the customer's name.");
        } else if (name.length() > BookingRules.MAX_NAME) {
            errors.put("name", "Please keep the name under 100 characters.");
        }

        String phone = trim(b.phone());
        long digits = phone.chars().filter(Character::isDigit).count();
        if (phone.isEmpty()) {
            errors.put("phone", "Please enter a phone number.");
        } else if (!BookingRules.PHONE_CHARS.matcher(phone).matches() || digits < 10 || digits > 13) {
            errors.put("phone", "Please check the phone number, for example 07700 900123.");
        }

        String email = trim(b.email());
        if (!email.isEmpty() && (email.length() > BookingRules.MAX_EMAIL || !BookingRules.EMAIL.matcher(email).matches())) {
            errors.put("email", "Please check the email address, or leave it empty.");
        }

        String notes = trim(b.notes());
        if (notes.length() > BookingRules.MAX_NOTES) {
            errors.put("notes", "Please keep the notes under 500 characters.");
        }

        String table = trim(b.table());
        if (table.length() > MAX_TABLE) {
            errors.put("table", "Please keep the table under 20 characters, for example 10 + 11.");
        }

        if (!errors.isEmpty()) {
            return new Result(null, Map.copyOf(errors));
        }
        return new Result(new Valid(date, time, party, name, nullIfEmpty(email), phone, nullIfEmpty(notes),
                nullIfEmpty(table)), Map.of());
    }

    private static String format(LocalTime t) {
        return t.format(H_MM).toLowerCase().replace(" ", "");
    }

    private static LocalDate parseDate(String s) {
        if (s == null) {
            return null;
        }
        try {
            return LocalDate.parse(s.strip());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static LocalTime parseTime(String s) {
        if (s == null || !BookingRules.TIME.matcher(s.strip()).matches()) {
            return null;
        }
        try {
            return LocalTime.parse(s.strip());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.strip();
    }

    private static String nullIfEmpty(String s) {
        return s.isEmpty() ? null : s;
    }
}
