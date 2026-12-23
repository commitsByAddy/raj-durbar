package uk.co.rajdurbar.api.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import uk.co.rajdurbar.api.hours.HoursRepository;
import uk.co.rajdurbar.api.hours.SpecialHours;
import uk.co.rajdurbar.api.hours.OpeningHours;

/** Same cases as web/src/lib/booking.test.ts, so the form and the API agree. */
class BookingRulesTest {

    private static final ZoneId UK = ZoneId.of("Europe/London");

    /** Hours from requirements 2.2, without a database. */
    private static final HoursRepository HOURS = new HoursRepository(null) {
        @Override
        public Optional<OpeningHours> forDay(int day) {
            return Optional.of(switch (day) {
                case 0 -> new OpeningHours(0, LocalTime.of(17, 0), LocalTime.of(22, 0), 30);
                case 5, 6 -> new OpeningHours(day, LocalTime.of(17, 0), LocalTime.of(23, 0), 30);
                default -> new OpeningHours(day, LocalTime.of(17, 30), LocalTime.of(22, 30), 30);
            });
        }

        @Override
        public Optional<SpecialHours> special(LocalDate date) {
            return Optional.empty();
        }
    };

    /** Thursday 3 Dec 2026 at the given UK time. */
    private static BookingRules rulesAt(int hour, int minute) {
        Clock clock = Clock.fixed(ZonedDateTime.of(2026, 12, 3, hour, minute, 0, 0, UK).toInstant(), UK);
        return new BookingRules(HOURS, clock);
    }

    private static BookingRequest request(String date, String time) {
        return new BookingRequest(date, time, 2, "Sam Patel", "sam@example.com", "07700 900123", "", "");
    }

    @Test
    void acceptsACompleteRequest() {
        BookingRules.Result r = rulesAt(9, 0).check(request("2026-12-05", "19:00"));
        assertThat(r.errors()).isEmpty();
        assertThat(r.valid().time()).isEqualTo(LocalTime.of(19, 0));
        assertThat(r.valid().notes()).isNull();
    }

    @Test
    void slotsRunEveryHalfHourToAnHourBeforeClosing() {
        BookingRules rules = rulesAt(9, 0);
        // Monday 5:30–10:30 pm → 5:30 … 9:30 pm
        assertThat(rules.check(request("2026-12-07", "17:30")).ok()).isTrue();
        assertThat(rules.check(request("2026-12-07", "21:30")).ok()).isTrue();
        assertThat(rules.check(request("2026-12-07", "17:00")).errors()).containsKey("time");
        assertThat(rules.check(request("2026-12-07", "22:00")).errors()).containsKey("time");
        assertThat(rules.check(request("2026-12-07", "18:15")).errors()).containsKey("time");
        // Saturday 5–11 pm → last table 10 pm
        assertThat(rules.check(request("2026-12-05", "22:00")).ok()).isTrue();
    }

    @Test
    void needsAnHourOfNoticeToday() {
        assertThat(rulesAt(18, 10).check(request("2026-12-03", "19:00")).errors()).containsKey("time");
        assertThat(rulesAt(18, 10).check(request("2026-12-03", "19:30")).ok()).isTrue();
        assertThat(rulesAt(18, 0).check(request("2026-12-03", "19:00")).ok()).isTrue();
    }

    @Test
    void aDayWithNothingLeftIsADateProblemLikeOnTheWebsite() {
        // 8:31 pm on a Thursday: last table is 9:30 pm, which needs booking by 8:30 pm.
        assertThat(rulesAt(20, 31).check(request("2026-12-03", "21:30")).errors())
                .containsEntry("date", "Please choose a day we have tables for.")
                .doesNotContainKey("time");
    }

    @Test
    void usesUkSummerTime() {
        // Wednesday 1 July 2026, 6:10 pm BST (17:10 UTC): earliest slot is 7:30 pm local.
        Clock bst = Clock.fixed(ZonedDateTime.of(2026, 7, 1, 18, 10, 0, 0, UK).toInstant(), UK);
        BookingRules rules = new BookingRules(HOURS, bst);
        assertThat(rules.check(request("2026-07-01", "19:00")).errors()).containsKey("time");
        assertThat(rules.check(request("2026-07-01", "19:30")).ok()).isTrue();
    }

    @Test
    void rejectsPastDaysAndNonsense() {
        BookingRules rules = rulesAt(9, 0);
        assertThat(rules.check(request("2026-12-02", "19:00")).errors()).containsKey("date");
        assertThat(rules.check(request("not-a-date", "19:00")).errors()).containsKey("date");
        assertThat(rules.check(request("2026-12-05", "7pm")).errors()).containsKey("time");
        assertThat(rules.check(request("2026-12-05", null)).errors())
                .containsEntry("time", "Please choose a time for your booking.");
    }

    @Test
    void checksGuestsAndContactDetails() {
        BookingRequest bad = new BookingRequest("2026-12-05", "19:00", 9, " ", "sam@", "123", "x".repeat(501), "");
        assertThat(rulesAt(9, 0).check(bad).errors())
                .containsOnlyKeys("partySize", "name", "email", "phone", "notes");
        BookingRequest missing = new BookingRequest("2026-12-05", "19:00", null, null, null, null, null, null);
        assertThat(rulesAt(9, 0).check(missing).errors())
                .containsEntry("email", "Please enter your email address, so we can confirm your table.")
                .containsKeys("partySize", "name", "phone");
    }
}
