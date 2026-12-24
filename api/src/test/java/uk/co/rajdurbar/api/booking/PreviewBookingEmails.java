package uk.co.rajdurbar.api.booking;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

/**
 * Writes each guest email as an HTML file and a text file, with sample data.
 * Open the HTML files in a browser to look at the layout.
 * Run: ./gradlew previewEmails (the files go to build/email-preview).
 */
public final class PreviewBookingEmails {

    private PreviewBookingEmails() {}

    public static void main(String[] args) throws IOException {
        Path dir = Path.of(args.length > 0 ? args[0] : "build/email-preview");
        Files.createDirectories(dir);
        BookingEmails.Details sam = new BookingEmails.Details("Sam Patel", LocalDate.of(2026, 12, 5),
                LocalTime.of(19, 30), 4);
        Map<String, BookingEmails.Email> emails = Map.of(
                "1-request-received", BookingEmails.requestReceived(sam),
                "2-confirmed", BookingEmails.confirmed(sam, "We've put you at the window table.\nSee you then!"),
                "3-declined", BookingEmails.declined(sam, "We're fully booked that night, sorry."),
                "4-changed", BookingEmails.changed(sam, true));
        for (var e : emails.entrySet()) {
            // The header image from web/public, as the website serves it.
            String base = Path.of("../web/public").toAbsolutePath().normalize().toUri().toString().replaceAll("/$", "");
            Files.writeString(dir.resolve(e.getKey() + ".html"), e.getValue().html().replace(EmailHtml.ASSET_BASE, base));
            Files.writeString(dir.resolve(e.getKey() + ".txt"),
                    "Subject: " + e.getValue().subject() + "\n\n" + e.getValue().body());
        }
        System.out.println("Wrote " + emails.size() + " emails to " + dir.toAbsolutePath());
    }
}
