package uk.co.rajdurbar.api.booking;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import uk.co.rajdurbar.api.email.OutboxRepository;

class BookingServiceTest {

    private static final ZoneId UK = ZoneId.of("Europe/London");
    /** Thursday 3 December 2026, 8 pm UK time. */
    private static final Clock EIGHT_PM = Clock.fixed(ZonedDateTime.of(2026, 12, 3, 20, 0, 0, 0, UK).toInstant(), UK);

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final OutboxRepository outbox = mock(OutboxRepository.class);
    private final BookingService service = new BookingService(bookings, outbox, EIGHT_PM, "https://example.test/");

    private static StaffBookingRules.Valid at(int hour) {
        return new StaffBookingRules.Valid(LocalDate.of(2026, 12, 3), LocalTime.of(hour, 0), 2, "Walk In",
                "walkin@example.com", "07700 900123", "", "");
    }

    @Test
    void aWalkInRecordedAfterItsTimeGetsNoEmail() {
        when(bookings.insertStaff(any())).thenReturn(UUID.randomUUID());

        service.createStaff(at(19));

        verify(outbox, never()).add(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aBookingStillToComeGetsTheConfirmation() {
        UUID id = UUID.randomUUID();
        when(bookings.insertStaff(any())).thenReturn(id);

        service.createStaff(at(21));

        verify(outbox).add(eq(id), eq("CONFIRMED"), eq("walkin@example.com"),
                eq("Your table is booked: Thursday 3 December, 9pm"), any(),
                // The header image comes from this environment's website.
                contains("<img src=\"https://example.test/email/header.png\""));
    }
}
