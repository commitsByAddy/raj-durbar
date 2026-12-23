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

class StaffBookingRulesTest {

    private static final ZoneId UK = ZoneId.of("Europe/London");

    /** Hours from requirements 2.2, closed Tuesdays for the closed-day case. */
    private static final HoursRepository HOURS = new HoursRepository(null) {
        @Override
        public Optional<OpeningHours> forDay(int day) {
            return switch (day) {
                case 2 -> Optional.empty();
                case 0 -> Optional.of(new OpeningHours(0, LocalTime.of(17, 0), LocalTime.of(22, 0), 30));
                case 5, 6 -> Optional.of(new OpeningHours(day, LocalTime.of(17, 0), LocalTime.of(23, 0), 30));
                default -> Optional.of(new OpeningHours(day, LocalTime.of(17, 30), LocalTime.of(22, 30), 30));
            };
        }

        /** Christmas Day closed; New Year's Eve open late. */
        @Override
        public Optional<SpecialHours> special(LocalDate date) {
            if (date.equals(LocalDate.of(2026, 12, 25))) {
                return Optional.of(new SpecialHours(date, null, null, "Christmas Day"));
            }
            if (date.equals(LocalDate.of(2026, 12, 31))) {
                return Optional.of(new SpecialHours(date, LocalTime.of(18, 0), LocalTime.of(23, 59), null));
            }
            return Optional.empty();
        }
    };

    /** Thursday 3 Dec 2026, 7 pm UK time: mid-service, so walk-ins are happening. */
    private static final StaffBookingRules RULES = new StaffBookingRules(HOURS,
            Clock.fixed(ZonedDateTime.of(2026, 12, 3, 19, 0, 0, 0, UK).toInstant(), UK));

    private static StaffBookingRequest phone(String date, String time, int party) {
        return new StaffBookingRequest(date, time, party, "Sam Patel", null, "07700 900123", null, null, null);
    }

    @Test
    void acceptsAPhoneBookingWithoutEmail() {
        StaffBookingRules.Result r = RULES.check(phone("2026-12-05", "19:00", 2), null);
        assertThat(r.errors()).isEmpty();
        assertThat(r.valid().email()).isNull();
        assertThat(r.valid().notes()).isNull();
        assertThat(r.valid().table()).isNull();
    }

    @Test
    void takesWalkInsNowAndOffTheHalfHour() {
        // Online bookings need an hour's notice and half-hour slots; staff don't.
        assertThat(RULES.check(phone("2026-12-03", "19:00", 2), null).ok()).isTrue();
        assertThat(RULES.check(phone("2026-12-03", "19:07", 2), null).ok()).isTrue();
        assertThat(RULES.check(phone("2026-12-03", "22:15", 2), null).ok()).isTrue();
    }

    @Test
    void onlyWhileOpen() {
        assertThat(RULES.check(phone("2026-12-03", "17:00", 2), null).errors()).containsKey("time");
        assertThat(RULES.check(phone("2026-12-03", "22:30", 2), null).errors()).containsKey("time");
        assertThat(RULES.check(phone("2026-12-08", "19:00", 2), null).errors())
                .containsEntry("date", "We're closed that day.");
    }

    @Test
    void specialHoursComeBeforeTheWeeklyHours() {
        // Christmas Day is a Friday, usually open; its special hours say closed.
        assertThat(RULES.check(phone("2026-12-25", "19:00", 2), null).errors())
                .containsEntry("date", "We're closed that day.");
        // New Year's Eve (Thursday, usually closes 22:30) is open until 23:59.
        assertThat(RULES.check(phone("2026-12-31", "23:00", 2), null).ok()).isTrue();
        assertThat(RULES.check(phone("2026-12-31", "17:30", 2), null).errors()).containsKey("time");
    }

    @Test
    void aBookingOnADayClosedLaterCanStillBeEdited() {
        LocalDate christmas = LocalDate.of(2026, 12, 25);
        // Same day and time as stored: no hours check, so the notes can change.
        assertThat(RULES.check(phone("2026-12-25", "19:00", 4), christmas, LocalTime.of(19, 0)).ok()).isTrue();
        // A new time on the closed day is still refused.
        assertThat(RULES.check(phone("2026-12-25", "20:00", 4), christmas, LocalTime.of(19, 0)).errors())
                .containsEntry("date", "We're closed that day.");
    }

    @Test
    void takesLargePartiesUpToFifty() {
        assertThat(RULES.check(phone("2026-12-05", "19:00", 20), null).ok()).isTrue();
        assertThat(RULES.check(phone("2026-12-05", "19:00", 50), null).ok()).isTrue();
        assertThat(RULES.check(phone("2026-12-05", "19:00", 51), null).errors()).containsKey("partySize");
        assertThat(RULES.check(phone("2026-12-05", "19:00", 0), null).errors()).containsKey("partySize");
    }

    @Test
    void refusesAPastDayUnlessItIsTheOneAlreadyStored() {
        LocalDate yesterday = LocalDate.of(2026, 12, 2);
        assertThat(RULES.check(phone("2026-12-02", "19:00", 2), null).errors()).containsKey("date");
        // Fixing the notes on last night's booking keeps its date.
        assertThat(RULES.check(phone("2026-12-02", "19:00", 2), yesterday).ok()).isTrue();
        // Moving it to another past day is still refused.
        assertThat(RULES.check(phone("2026-12-01", "19:00", 2), yesterday).errors()).containsKey("date");
    }

    @Test
    void needsNameAndPhone() {
        StaffBookingRequest r = new StaffBookingRequest("2026-12-05", "19:00", 2, " ", null, "", null, null, null);
        assertThat(RULES.check(r, null).errors()).containsKeys("name", "phone");
        StaffBookingRequest shortPhone = new StaffBookingRequest("2026-12-05", "19:00", 2, "Sam", null, "12345",
                null, null, null);
        assertThat(RULES.check(shortPhone, null).errors()).containsKey("phone");
    }

    @Test
    void checksOptionalFieldsOnlyWhenGiven() {
        StaffBookingRequest r = new StaffBookingRequest("2026-12-05", "19:00", 2, "Sam", "not-an-email",
                "07700 900123", "x".repeat(501), "1".repeat(21), null);
        assertThat(RULES.check(r, null).errors()).containsKeys("email", "notes", "table");

        StaffBookingRequest ok = new StaffBookingRequest("2026-12-05", "19:00", 2, "Sam", " sam@example.com ",
                "07700 900123", " window seat ", "10 + 11", null);
        StaffBookingRules.Valid v = RULES.check(ok, null).valid();
        assertThat(v.email()).isEqualTo("sam@example.com");
        assertThat(v.notes()).isEqualTo("window seat");
        assertThat(v.table()).isEqualTo("10 + 11");
    }

    @Test
    void emptyStringsClearOptionalFields() {
        StaffBookingRequest r = new StaffBookingRequest("2026-12-05", "19:00", 2, "Sam", "", "07700 900123", "",
                "", null);
        StaffBookingRules.Valid v = RULES.check(r, null).valid();
        assertThat(v.email()).isNull();
        assertThat(v.notes()).isNull();
        assertThat(v.table()).isNull();
    }
}
