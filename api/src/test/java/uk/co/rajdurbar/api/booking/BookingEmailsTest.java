package uk.co.rajdurbar.api.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

class BookingEmailsTest {

    /** Saturday 5 December 2026, 7pm, for 3. */
    private static final BookingEmails.Details SAM =
            new BookingEmails.Details("Sam Patel", LocalDate.of(2026, 12, 5), LocalTime.of(19, 0), 3);

    @Test
    void writesTimesTheWayPeopleSayThem() {
        assertThat(BookingEmails.time(LocalTime.of(19, 0))).isEqualTo("7pm");
        assertThat(BookingEmails.time(LocalTime.of(17, 30))).isEqualTo("5:30pm");
        assertThat(BookingEmails.time(LocalTime.of(12, 0))).isEqualTo("12pm");
        assertThat(BookingEmails.time(LocalTime.of(0, 15))).isEqualTo("12:15am");
        assertThat(BookingEmails.when(SAM)).isEqualTo("Saturday 5 December at 7pm");
    }

    @Test
    void requestReceivedSaysItIsNotConfirmedYet() {
        BookingEmails.Email e = BookingEmails.requestReceived(SAM);
        assertThat(e.kind()).isEqualTo(BookingEmails.Kind.REQUEST_RECEIVED);
        assertThat(e.body()).startsWith("Hello Sam Patel,")
                .contains("a table for 3 on Saturday 5 December at 7pm")
                .contains("It isn't confirmed yet")
                .contains("01932 348400");
    }

    @Test
    void confirmedHasTheDetailsAndStaffNote() {
        BookingEmails.Email e = BookingEmails.confirmed(SAM, "  We've put you by the window.\nSee you then!  ");
        assertThat(e.subject()).isEqualTo("Your table is booked: Saturday 5 December, 7pm");
        assertThat(e.body())
                .contains("  A table for 3\n  Saturday 5 December at 7pm\n  Raj Durbar, 31 The Broadway")
                .contains("A note from us:\n\n  We've put you by the window.\n  See you then!\n");
    }

    @Test
    void leavesOutAnEmptyNote() {
        assertThat(BookingEmails.confirmed(SAM, null).body()).doesNotContain("A note from us");
        assertThat(BookingEmails.declined(SAM, "  ").body()).doesNotContain("A note from us");
    }

    @Test
    void declinedOffersToFindAnotherTime() {
        BookingEmails.Email e = BookingEmails.declined(SAM, "We're full that night, sorry.");
        assertThat(e.subject()).isEqualTo("About your booking request for Saturday 5 December, 7pm");
        assertThat(e.body()).contains("Sorry, we can't take your booking for a table for 3 on Saturday 5 December at 7pm.")
                .contains("We're full that night, sorry.")
                .contains("call us on 01932 348400 and we'll try to find another time");
    }

    @Test
    void changedSaysWhetherItIsConfirmed() {
        assertThat(BookingEmails.changed(SAM, true).body()).contains("Your table is confirmed.");
        assertThat(BookingEmails.changed(SAM, false).body()).contains("It isn't confirmed yet.");
    }

    @Test
    void htmlHasTheSameContentAsTheText() {
        BookingEmails.Email e = BookingEmails.confirmed(SAM, "We've put you by the window.");
        assertThat(e.html()).startsWith("<!DOCTYPE html>")
                .contains("Hello Sam Patel,")
                .contains("A table for 3")
                .contains("Saturday 5 December at 7pm")
                .contains("31 The Broadway")
                .contains("A note from us")
                .contains("We&#39;ve put you by the window.")
                .contains("href=\"tel:01932348400\"");
    }

    @Test
    void htmlEscapesWhatGuestsAndStaffType() {
        BookingEmails.Details evil = new BookingEmails.Details("<script>alert(1)</script> & co",
                LocalDate.of(2026, 12, 5), LocalTime.of(19, 0), 2);
        BookingEmails.Email e = BookingEmails.declined(evil, "<img src=x onerror=alert(1)>\n\"quoted\"");
        assertThat(e.html())
                .doesNotContain("<script>")
                // Only one image tag: the header. Guest and staff text makes none.
                .containsOnlyOnce("<img")
                .contains("&lt;script&gt;alert(1)&lt;/script&gt; &amp; co")
                .contains("&lt;img src=x onerror=alert(1)&gt;<br>\n&quot;quoted&quot;");
        // The plain text keeps the characters as typed.
        assertThat(e.body()).contains("Hello <script>alert(1)</script> & co,");
    }

    @Test
    void theHeaderIsAnImageSoDarkModeCannotRecolourIt() {
        String html = BookingEmails.requestReceived(SAM).html();
        assertThat(html).contains("<img src=\"" + EmailHtml.ASSET_BASE + "/email/header.png\"")
                .contains("alt=\"Raj Durbar · Indian &amp; Nepalese restaurant · New Haw\"")
                // No dark page colour, which the Gmail app on iPhone turned pink.
                .doesNotContain("#2a0a10");
    }

    @Test
    void textFromPeopleCannotMakeATemplateToken() {
        var d = new BookingEmails.Details("{{assetBase}} {site}", LocalDate.of(2026, 12, 5), LocalTime.of(19, 0), 2);
        String html = BookingEmails.declined(d, "{body}").html();
        assertThat(html).contains("Hello &#123;&#123;assetBase}} &#123;site},").contains("&#123;body}")
                // Only the header image has the token.
                .containsOnlyOnce(EmailHtml.ASSET_BASE);
    }

    @Test
    void htmlLeavesOutAnEmptyNote() {
        assertThat(BookingEmails.confirmed(SAM, " ").html()).doesNotContain("A note from us");
    }

    @Test
    void textIsUnchangedByTheHtmlLayout() {
        assertThat(BookingEmails.requestReceived(SAM).body()).isEqualTo("""
                Hello Sam Patel,

                Thanks for your request for a table for 3 on Saturday 5 December at 7pm.

                It isn't confirmed yet. We'll check and email you shortly. If it's urgent, call us on 01932 348400.

                Raj Durbar
                01932 348400
                """);
        assertThat(BookingEmails.confirmed(SAM, "By the window.").body()).isEqualTo("""
                Hello Sam Patel,

                Your booking is confirmed:

                  A table for 3
                  Saturday 5 December at 7pm
                  Raj Durbar, 31 The Broadway, New Haw, Addlestone KT15 3EU

                A note from us:

                  By the window.

                If you need to change or cancel, reply to this email or call us on 01932 348400.

                See you soon,

                Raj Durbar
                01932 348400
                """);
    }

    @Test
    void subjectsNeverCarryTheGuestsName() {
        for (BookingEmails.Email e : new BookingEmails.Email[] {BookingEmails.requestReceived(SAM),
                BookingEmails.confirmed(SAM, "x"), BookingEmails.declined(SAM, "x"), BookingEmails.changed(SAM, true)}) {
            assertThat(e.subject()).doesNotContain("Sam");
        }
    }
}
