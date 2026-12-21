package uk.co.rajdurbar.api.booking;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * The guest emails in requirements.md 2.3, as plain text. Subjects carry no
 * guest details. Guests reply to these emails, so replies land in info@.
 */
final class BookingEmails {

    enum Kind { REQUEST_RECEIVED, CONFIRMED, DECLINED, CHANGED }

    record Email(Kind kind, String subject, String body) {}

    /** What the guest booked, as the email describes it. */
    record Details(String name, LocalDate date, LocalTime time, int partySize) {}

    static final String PHONE = "01932 348400";
    private static final String ADDRESS = "Raj Durbar, 31 The Broadway, New Haw, Addlestone KT15 3EU";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK);
    private static final String SIGN_OFF = "\n\nRaj Durbar\n" + PHONE + "\n";

    private BookingEmails() {}

    static Email requestReceived(Details d) {
        return new Email(Kind.REQUEST_RECEIVED, "We've got your booking request",
                hello(d) + "Thanks for your request for " + table(d) + " on " + when(d) + ".\n\n"
                        + "It isn't confirmed yet. We'll check and email you shortly. If it's urgent, call us on "
                        + PHONE + "." + SIGN_OFF);
    }

    static Email confirmed(Details d, String message) {
        return new Email(Kind.CONFIRMED, "Your table is booked: " + shortWhen(d),
                hello(d) + "Your booking is confirmed:\n\n"
                        + "  " + capitalise(table(d)) + "\n"
                        + "  " + capitalise(when(d)) + "\n"
                        + "  " + ADDRESS + "\n"
                        + fromUs(message)
                        + "\nIf you need to change or cancel, reply to this email or call us on " + PHONE + "."
                        + "\n\nSee you soon," + SIGN_OFF);
    }

    static Email declined(Details d, String message) {
        return new Email(Kind.DECLINED, "About your booking request for " + shortWhen(d),
                hello(d) + "Sorry, we can't take your booking for " + table(d) + " on " + when(d) + ".\n"
                        + fromUs(message)
                        + "\nPlease call us on " + PHONE + " and we'll try to find another time." + SIGN_OFF);
    }

    /** Staff changed the date, time or party size. {@code confirmed} says whether it's still waiting. */
    static Email changed(Details d, boolean confirmed) {
        return new Email(Kind.CHANGED, "Your booking has changed: " + shortWhen(d),
                hello(d) + "We've updated your booking. It's now:\n\n"
                        + "  " + capitalise(table(d)) + "\n"
                        + "  " + capitalise(when(d)) + "\n\n"
                        + (confirmed ? "Your table is confirmed." : "It isn't confirmed yet. We'll email you shortly.")
                        + "\n\nIf this isn't right, reply to this email or call us on " + PHONE + "." + SIGN_OFF);
    }

    private static String hello(Details d) {
        return "Hello " + d.name() + ",\n\n";
    }

    private static String fromUs(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }
        return "\nA note from us:\n\n  " + message.strip().replace("\n", "\n  ") + "\n";
    }

    private static String table(Details d) {
        return "a table for " + d.partySize();
    }

    /** "Saturday 5 December at 7pm" */
    static String when(Details d) {
        return d.date().format(DAY) + " at " + time(d.time());
    }

    /** "Saturday 5 December, 7pm" */
    private static String shortWhen(Details d) {
        return d.date().format(DAY) + ", " + time(d.time());
    }

    /** "7pm", "7:30pm" */
    static String time(LocalTime t) {
        int hour = t.getHour() % 12 == 0 ? 12 : t.getHour() % 12;
        String minutes = t.getMinute() == 0 ? "" : String.format(":%02d", t.getMinute());
        return hour + minutes + (t.getHour() < 12 ? "am" : "pm");
    }

    private static String capitalise(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
