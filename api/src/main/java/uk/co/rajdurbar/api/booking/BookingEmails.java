package uk.co.rajdurbar.api.booking;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * The guest emails in requirements.md 2.3. Each email is a list of blocks.
 * The blocks give a plain-text body and an HTML body with the same content.
 * Subjects contain no guest details. Guests can reply, and the replies go to info@.
 */
final class BookingEmails {

    enum Kind { REQUEST_RECEIVED, CONFIRMED, DECLINED, CHANGED }

    record Email(Kind kind, String subject, String body, String html) {}

    /** What the guest booked, as the email describes it. */
    record Details(String name, LocalDate date, LocalTime time, int partySize) {}

    /** Parts of an email body. */
    sealed interface Block permits Paragraph, Facts, Note {}

    record Paragraph(String text) implements Block {}

    /** The booking details, one per line, in a box. */
    record Facts(List<String> lines) implements Block {}

    /** An optional message from the staff. */
    record Note(String message) implements Block {}

    static final String PHONE = "01932 348400";
    private static final String ADDRESS = "Raj Durbar, 31 The Broadway, New Haw, Addlestone KT15 3EU";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK);
    private static final String SIGN_OFF = "\n\nRaj Durbar\n" + PHONE + "\n";

    private BookingEmails() {}

    static Email requestReceived(Details d) {
        return email(Kind.REQUEST_RECEIVED, "We've got your booking request", d,
                new Paragraph("Thanks for your request for " + table(d) + " on " + when(d) + "."),
                new Paragraph("It isn't confirmed yet. We'll check and email you shortly. If it's urgent, call us on "
                        + PHONE + "."));
    }

    static Email confirmed(Details d, String message) {
        return email(Kind.CONFIRMED, "Your table is booked: " + shortWhen(d), d,
                new Paragraph("Your booking is confirmed:"),
                new Facts(List.of(capitalise(table(d)), capitalise(when(d)), ADDRESS)),
                note(message),
                new Paragraph("If you need to change or cancel, reply to this email or call us on " + PHONE + "."),
                new Paragraph("See you soon,"));
    }

    static Email declined(Details d, String message) {
        return email(Kind.DECLINED, "About your booking request for " + shortWhen(d), d,
                new Paragraph("Sorry, we can't take your booking for " + table(d) + " on " + when(d) + "."),
                note(message),
                new Paragraph("Please call us on " + PHONE + " and we'll try to find another time."));
    }

    /** Staff changed the date, time or party size. {@code confirmed} says whether it's still waiting. */
    static Email changed(Details d, boolean confirmed) {
        return email(Kind.CHANGED, "Your booking has changed: " + shortWhen(d), d,
                new Paragraph("We've updated your booking. It's now:"),
                new Facts(List.of(capitalise(table(d)), capitalise(when(d)))),
                new Paragraph(confirmed ? "Your table is confirmed." : "It isn't confirmed yet. We'll email you shortly."),
                new Paragraph("If this isn't right, reply to this email or call us on " + PHONE + "."));
    }

    /** Null blocks (an empty note) are left out. */
    private static Email email(Kind kind, String subject, Details d, Block... blocks) {
        List<Block> body = Stream.of(blocks).filter(Objects::nonNull).toList();
        String greeting = "Hello " + d.name() + ",";
        return new Email(kind, subject, text(greeting, body), EmailHtml.render(subject, greeting, body));
    }

    private static String text(String greeting, List<Block> blocks) {
        List<String> parts = new ArrayList<>();
        parts.add(greeting);
        for (Block b : blocks) {
            parts.add(switch (b) {
                case Paragraph p -> p.text();
                case Facts f -> "  " + String.join("\n  ", f.lines());
                case Note n -> "A note from us:\n\n  " + n.message().replace("\n", "\n  ");
            });
        }
        return String.join("\n\n", parts) + SIGN_OFF;
    }

    private static Note note(String message) {
        return message == null || message.isBlank() ? null : new Note(message.strip());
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
