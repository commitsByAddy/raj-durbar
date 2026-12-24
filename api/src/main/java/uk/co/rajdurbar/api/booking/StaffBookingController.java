package uk.co.rajdurbar.api.booking;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import uk.co.rajdurbar.api.staff.StaffActivity;
import uk.co.rajdurbar.api.staff.StaffRole;
import uk.co.rajdurbar.api.web.Problems;

/**
 * Staff bookings screen (requirements.md 2.4): list by day, filter by status,
 * add, edit, confirm, decline, cancel. {@code StaffWebConfig} requires a
 * session for every path here. Guest details are never logged (hld.md 3.4).
 */
@RestController
public class StaffBookingController {

    static final String PATH = "/api/staff/bookings";

    private static final Logger log = LoggerFactory.getLogger(StaffBookingController.class);
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    /** A booking as the staff screen shows it. Guest fields are null once anonymised. */
    public record View(UUID id, LocalDate date, String time, int partySize, String status, String name,
            String email, String phone, String notes, String table, String source, OffsetDateTime createdAt,
            boolean anonymised, LastChange lastChange) {

        static View of(BookingRepository.Row r, LastChange lastChange) {
            return new View(r.id(), r.bookingDate(), r.bookingTime().format(HH_MM), r.partySize(), r.status(),
                    r.guestName(), r.guestEmail(), r.guestPhone(), r.notes(), r.tableLabel(), r.source(),
                    r.createdAt(), r.anonymisedAt() != null, lastChange);
        }
    }

    /** The last staff change of a booking: which login, what and when. Null if none. */
    public record LastChange(String by, String action, OffsetDateTime at) {}

    /** Optional body of {@code :confirm} / {@code :decline}: a note for the guest's email. */
    public record DecisionRequest(String message) {}

    static final int MAX_MESSAGE = 500;

    private final StaffBookingRules rules;
    private final BookingRepository bookings;
    private final BookingService service;
    private final Clock clock;
    private final StaffActivity activity;

    public StaffBookingController(StaffBookingRules rules, BookingRepository bookings, BookingService service,
            Clock clock, StaffActivity activity) {
        this.rules = rules;
        this.bookings = bookings;
        this.service = service;
        this.clock = clock;
        this.activity = activity;
    }

    /**
     * {@code ?date=YYYY-MM-DD} for one day, otherwise everything from today on.
     * {@code ?status=PENDING} etc. narrows either. 200 {@code {"bookings": [...]}}.
     */
    @GetMapping(PATH)
    public ResponseEntity<?> list(@RequestParam(required = false) String date,
            @RequestParam(required = false) String status) {
        BookingStatus filter = null;
        if (status != null && !status.isBlank()) {
            filter = BookingStatus.parse(status);
            if (filter == null) {
                return errors(Map.of("status", "Unknown status."));
            }
        }
        List<BookingRepository.Row> rows;
        if (date == null || date.isBlank()) {
            rows = bookings.from(LocalDate.now(clock), filter);
        } else {
            LocalDate day;
            try {
                day = LocalDate.parse(date.strip());
            } catch (DateTimeParseException e) {
                return errors(Map.of("date", "Please choose a day."));
            }
            rows = bookings.forDay(day, filter);
        }
        Map<UUID, StaffActivity.Entry> last = activity.lastForBookings(rows.stream().map(BookingRepository.Row::id).toList());
        boolean showBy = showBy();
        return ResponseEntity.ok(Map.of("bookings", rows.stream().map(r -> View.of(r, lastChange(last.get(r.id()), showBy))).toList()));
    }

    /** A phone or walk-in booking, saved as CONFIRMED. 201 with the booking, or 400 {@code {"errors": …}}. */
    @PostMapping(PATH)
    public ResponseEntity<?> create(@RequestBody StaffBookingRequest request) {
        if (request.status() != null) {
            return errors(Map.of("status", "New bookings are always confirmed."));
        }
        StaffBookingRules.Result result = rules.check(request, null);
        if (!result.ok()) {
            return errors(result.errors());
        }
        UUID id = service.createStaff(result.valid());
        log.info("Staff booking {} added for {} {} ({} guests)", id, result.valid().date(), result.valid().time(),
                result.valid().partySize());
        activity.record("ADDED", id, "Booking added for " + result.valid().date() + " " + result.valid().time());
        return ResponseEntity.created(URI.create(PATH + "/" + id))
                .body(Map.of("booking", withLastChange(id)));
    }

    /**
     * Accept a booking request and email the guest (requirements.md 2.2), with
     * an optional {@code {"message": "…"}} for the email. Its own action, not a
     * PATCH, because of the email. Only from PENDING. Repeating it on an already
     * confirmed booking is a harmless 200 that sends nothing, so the tablet can retry.
     */
    @PostMapping(PATH + "/{id}:confirm")
    public ResponseEntity<?> confirm(@PathVariable String id,
            @RequestBody(required = false) DecisionRequest body) {
        return decide(id, BookingStatus.CONFIRMED, body);
    }

    /** Turn a booking request down and email the guest. Same rules as {@link #confirm}. */
    @PostMapping(PATH + "/{id}:decline")
    public ResponseEntity<?> decline(@PathVariable String id,
            @RequestBody(required = false) DecisionRequest body) {
        return decide(id, BookingStatus.DECLINED, body);
    }

    private ResponseEntity<?> decide(String id, BookingStatus decision, DecisionRequest body) {
        String message = body == null || body.message() == null ? null : body.message().strip();
        if (message != null && message.length() > MAX_MESSAGE) {
            return errors(Map.of("message", "Please keep the message under " + MAX_MESSAGE + " characters."));
        }
        Lookup lookup = lookUp(id);
        if (lookup.failure() != null) {
            return lookup.failure();
        }
        BookingRepository.Row stored = lookup.row();
        BookingStatus current = BookingStatus.parse(stored.status());
        if (current == decision) {
            return ResponseEntity.ok(Map.of("booking", withLastChange(stored)));
        }
        if (current != BookingStatus.PENDING) {
            return Problems.notAllowedNow("status", "Only a pending request can be " + label(decision)
                    + ". This one is " + label(current) + ".");
        }
        if (!service.decide(stored, current, decision, message)) {
            return changedElsewhere();
        }
        log.info("Booking {} {} -> {}", stored.id(), current, decision);
        activity.record(decision.name(), stored.id(), "Booking " + label(decision));
        return ResponseEntity.ok(Map.of("booking", withLastChange(stored.id())));
    }

    /**
     * Edit details and/or set the status to CANCELLED or NO_SHOW (or back to
     * CONFIRMED from NO_SHOW, to undo a mis-tap). Changing the date, time or
     * party size of a pending or confirmed booking emails the guest. Confirming
     * or declining a request uses {@code :confirm} / {@code :decline}. 200 with the booking;
     * 400 field errors; 404 unknown; 409 when another device changed it first,
     * or it's anonymised.
     */
    @PatchMapping(PATH + "/{id}")
    public ResponseEntity<?> update(@PathVariable String id,
            @RequestBody StaffBookingRequest request) {
        Lookup lookup = lookUp(id);
        if (lookup.failure() != null) {
            return lookup.failure();
        }
        BookingRepository.Row stored = lookup.row();
        BookingStatus current = BookingStatus.parse(stored.status());

        BookingStatus next = current;
        if (request.status() != null) {
            next = BookingStatus.parse(request.status());
            if (next == null) {
                return errors(Map.of("status", "Unknown status."));
            }
            if (current == BookingStatus.PENDING && next == BookingStatus.CONFIRMED) {
                return Problems.notAllowedNow("status", "Use Confirm to accept a booking request.");
            }
            if (next == BookingStatus.DECLINED && current != BookingStatus.DECLINED) {
                return Problems.notAllowedNow("status", "Use Decline to turn a booking request down.");
            }
            if (next != current && !current.canBecome(next)) {
                return Problems.notAllowedNow("status", "A " + label(current) + " booking can't be marked "
                        + label(next) + ".");
            }
        }

        StaffBookingRules.Valid valid;
        if (request.changesDetails()) {
            if (!current.editable()) {
                return Problems.notAllowedNow("status", "A " + label(current) + " booking can't be changed.");
            }
            StaffBookingRules.Result result = rules.check(merge(stored, request), stored.bookingDate(), stored.bookingTime());
            if (!result.ok()) {
                return errors(result.errors());
            }
            valid = result.valid();
        } else {
            valid = BookingService.asStored(stored);
        }

        if (!service.update(stored, current, valid, next)) {
            return changedElsewhere();
        }
        if (next != current) {
            log.info("Booking {} {} -> {}", stored.id(), current, next);
            activity.record(next.name(), stored.id(), "Booking marked " + label(next));
        } else if (request.changesDetails()) {
            log.info("Booking {} edited", stored.id());
            activity.record("EDITED", stored.id(), "Booking edited");
        }
        return ResponseEntity.ok(Map.of("booking", withLastChange(stored.id())));
    }

    private View withLastChange(UUID id) {
        return withLastChange(bookings.find(id).orElseThrow());
    }

    private View withLastChange(BookingRepository.Row r) {
        return View.of(r, lastChange(activity.lastForBookings(List.of(r.id())).get(r.id()), showBy()));
    }

    /**
     * {@code by} only for the Admin: a Staff session must not see the word
     * "Admin" (nothing shows Staff that an Admin login exists).
     */
    private static boolean showBy() {
        // Fail closed: with no role (not through the interceptor), do not show it.
        return StaffRole.is(StaffRole.ADMIN);
    }

    private static LastChange lastChange(StaffActivity.Entry e, boolean showBy) {
        if (e == null) {
            return null;
        }
        String by = showBy ? StaffRole.valueOf(e.role()).label() : null;
        return new LastChange(by, e.action(), e.at());
    }

    /** The booking, or the response to send instead (404 unknown, 409 anonymised). */
    private record Lookup(BookingRepository.Row row, ResponseEntity<?> failure) {}

    private Lookup lookUp(String id) {
        Optional<BookingRepository.Row> found = parseId(id).flatMap(bookings::find);
        if (found.isEmpty()) {
            return new Lookup(null, Problems.notFound("We couldn't find that booking."));
        }
        if (found.get().anonymisedAt() != null) {
            return new Lookup(null,
                    Problems.detailsRemoved("This booking is over a year old and its details have been removed."));
        }
        return new Lookup(found.get(), null);
    }

    private static ResponseEntity<?> changedElsewhere() {
        return Problems.changedElsewhere("This booking was just changed on another device. Please refresh and try again.");
    }

    /** The stored booking with the request's non-null fields laid over it. */
    private static StaffBookingRequest merge(BookingRepository.Row s, StaffBookingRequest r) {
        return new StaffBookingRequest(
                r.date() != null ? r.date() : s.bookingDate().toString(),
                r.time() != null ? r.time() : s.bookingTime().format(HH_MM),
                r.partySize() != null ? r.partySize() : Integer.valueOf(s.partySize()),
                r.name() != null ? r.name() : s.guestName(),
                r.email() != null ? r.email() : s.guestEmail(),
                r.phone() != null ? r.phone() : s.guestPhone(),
                r.notes() != null ? r.notes() : s.notes(),
                r.table() != null ? r.table() : s.tableLabel(),
                null);
    }

    private static Optional<UUID> parseId(String id) {
        try {
            return Optional.of(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String label(BookingStatus s) {
        return s == BookingStatus.NO_SHOW ? "no-show" : s.name().toLowerCase();
    }

    private static ResponseEntity<?> errors(Map<String, String> errors) {
        return Problems.fields(errors);
    }
}
