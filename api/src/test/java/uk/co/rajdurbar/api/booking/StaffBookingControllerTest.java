package uk.co.rajdurbar.api.booking;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import uk.co.rajdurbar.api.email.OutboxRepository;
import uk.co.rajdurbar.api.web.ApiErrors;

/**
 * Routing and status rules without a database, so they run on any machine.
 * The full flow against PostgreSQL is in ApiIntegrationTest.
 */
class StaffBookingControllerTest {

    private static final UUID ID = UUID.fromString("11111111-2222-3333-4444-555555555555");

    private BookingRepository bookings;
    private OutboxRepository outbox;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        bookings = mock(BookingRepository.class);
        outbox = mock(OutboxRepository.class);
        StaffBookingController controller = new StaffBookingController(mock(StaffBookingRules.class), bookings,
                new BookingService(bookings, outbox, Clock.systemUTC(), "https://example.test"), Clock.systemUTC(),
                mock(uk.co.rajdurbar.api.staff.StaffActivity.class));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new ApiErrors()).build();
    }

    private static BookingRepository.Row row(BookingStatus status) {
        return new BookingRepository.Row(ID, LocalDate.of(2026, 12, 5), LocalTime.of(19, 0), 2, status.name(),
                "Sam Patel", "sam@example.com", "07700 900123", null, null, "WEB", OffsetDateTime.now(), null);
    }

    @Test
    void confirmsAPendingRequest() throws Exception {
        when(bookings.find(ID)).thenReturn(Optional.of(row(BookingStatus.PENDING)),
                Optional.of(row(BookingStatus.CONFIRMED)));
        when(bookings.update(eq(ID), eq(BookingStatus.PENDING), any(), eq(BookingStatus.CONFIRMED))).thenReturn(true);

        mvc.perform(post("/api/staff/bookings/" + ID + ":confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.id", is(ID.toString())))
                .andExpect(jsonPath("$.booking.status", is("CONFIRMED")));
    }

    @Test
    void declinesAPendingRequest() throws Exception {
        when(bookings.find(ID)).thenReturn(Optional.of(row(BookingStatus.PENDING)),
                Optional.of(row(BookingStatus.DECLINED)));
        when(bookings.update(eq(ID), eq(BookingStatus.PENDING), any(), eq(BookingStatus.DECLINED))).thenReturn(true);

        mvc.perform(post("/api/staff/bookings/" + ID + ":decline"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status", is("DECLINED")));
    }

    @Test
    void confirmingQueuesTheGuestEmailWithStaffsNote() throws Exception {
        when(bookings.find(ID)).thenReturn(Optional.of(row(BookingStatus.PENDING)),
                Optional.of(row(BookingStatus.CONFIRMED)));
        when(bookings.update(eq(ID), eq(BookingStatus.PENDING), any(), eq(BookingStatus.CONFIRMED))).thenReturn(true);

        mvc.perform(post("/api/staff/bookings/" + ID + ":confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Window table for you.\"}"))
                .andExpect(status().isOk());

        verify(outbox).add(eq(ID), eq("CONFIRMED"), eq("sam@example.com"),
                eq("Your table is booked: Saturday 5 December, 7pm"),
                org.mockito.ArgumentMatchers.contains("Window table for you."),
                org.mockito.ArgumentMatchers.contains("Window table for you."));
    }

    @Test
    void refusesAnOverlongNote() throws Exception {
        mvc.perform(post("/api/staff/bookings/" + ID + ":decline").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.message").exists());
        verify(bookings, never()).update(any(), any(), any(), any());
    }

    @Test
    void aLostRaceQueuesNoEmail() throws Exception {
        when(bookings.find(ID)).thenReturn(Optional.of(row(BookingStatus.PENDING)));
        when(bookings.update(any(), any(), any(), any())).thenReturn(false);

        mvc.perform(post("/api/staff/bookings/" + ID + ":confirm")).andExpect(status().isConflict());
        verify(outbox, never()).add(any(), any(), any(), any(), any(), any());
    }

    @Test
    void repeatingAConfirmChangesNothing() throws Exception {
        when(bookings.find(ID)).thenReturn(Optional.of(row(BookingStatus.CONFIRMED)));

        mvc.perform(post("/api/staff/bookings/" + ID + ":confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status", is("CONFIRMED")));
        verify(bookings, never()).update(any(), any(), any(), any());
        verify(outbox, never()).add(any(), any(), any(), any(), any(), any());
    }

    @Test
    void decidesOnlyPendingRequests() throws Exception {
        when(bookings.find(ID)).thenReturn(Optional.of(row(BookingStatus.CANCELLED)));

        mvc.perform(post("/api/staff/bookings/" + ID + ":confirm"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type", is("https://rajdurbar.co.uk/problems/not-allowed-now")))
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.detail", is("Only a pending request can be confirmed. This one is cancelled.")))
                .andExpect(jsonPath("$.instance", is("/api/staff/bookings/" + ID + ":confirm")))
                .andExpect(jsonPath("$.errors.status",
                        is("Only a pending request can be confirmed. This one is cancelled.")));
    }

    @Test
    void reportsALostRace() throws Exception {
        when(bookings.find(ID)).thenReturn(Optional.of(row(BookingStatus.PENDING)));
        when(bookings.update(any(), any(), any(), any())).thenReturn(false);

        mvc.perform(post("/api/staff/bookings/" + ID + ":decline"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type", is("https://rajdurbar.co.uk/problems/changed-elsewhere")))
                .andExpect(jsonPath("$.message", is("This booking was just changed on another device. Please refresh and try again.")));
    }

    @Test
    void unknownOrMalformedIdsAreNotFound() throws Exception {
        when(bookings.find(any())).thenReturn(Optional.empty());

        mvc.perform(post("/api/staff/bookings/" + ID + ":confirm")).andExpect(status().isNotFound());
        mvc.perform(post("/api/staff/bookings/not-a-uuid:confirm")).andExpect(status().isNotFound());
    }

    @Test
    void patchPointsAtConfirmAndDecline() throws Exception {
        when(bookings.find(ID)).thenReturn(Optional.of(row(BookingStatus.PENDING)));

        mvc.perform(patch("/api/staff/bookings/" + ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status", is("Use Confirm to accept a booking request.")));
        mvc.perform(patch("/api/staff/bookings/" + ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DECLINED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status", is("Use Decline to turn a booking request down.")));
        verify(bookings, never()).update(any(), any(), any(), any());
    }

    @Test
    void badJsonAndBugsAreProblemsToo() throws Exception {
        mvc.perform(patch("/api/staff/bookings/" + ID).contentType(MediaType.APPLICATION_JSON).content("{nope"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type", is("https://rajdurbar.co.uk/problems/unreadable")));

        when(bookings.find(any())).thenThrow(new IllegalStateException("select * from booking -- secret"));
        mvc.perform(post("/api/staff/bookings/" + ID + ":confirm"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", is(500)))
                .andExpect(jsonPath("$.detail").doesNotExist())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))));
    }

    @Test
    void patchCanStillUndoANoShow() throws Exception {
        when(bookings.find(ID)).thenReturn(Optional.of(row(BookingStatus.NO_SHOW)),
                Optional.of(row(BookingStatus.CONFIRMED)));
        when(bookings.update(eq(ID), eq(BookingStatus.NO_SHOW), any(), eq(BookingStatus.CONFIRMED))).thenReturn(true);

        mvc.perform(patch("/api/staff/bookings/" + ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status", is("CONFIRMED")));
    }
}
