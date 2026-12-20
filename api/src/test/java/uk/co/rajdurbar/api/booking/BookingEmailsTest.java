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
    void subjectsNeverCarryTheGuestsName() {
        for (BookingEmails.Email e : new BookingEmails.Email[] {BookingEmails.requestReceived(SAM),
                BookingEmails.confirmed(SAM, "x"), BookingEmails.declined(SAM, "x"), BookingEmails.changed(SAM, true)}) {
            assertThat(e.subject()).doesNotContain("Sam");
        }
    }
}
