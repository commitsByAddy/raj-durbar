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
            boolean anonymised) {

        static View of(BookingRepository.Row r) {
            return new View(r.id(), r.bookingDate(), r.bookingTime().format(HH_MM), r.partySize(), r.status(),
                    r.guestName(), r.guestEmail(), r.guestPhone(), r.notes(), r.tableLabel(), r.source(),
                    r.createdAt(), r.anonymisedAt() != null);
        }
    }

    private final StaffBookingRules rules;
    private final BookingRepository bookings;
    private final Clock clock;

    public StaffBookingController(StaffBookingRules rules, BookingRepository bookings, Clock clock) {
        this.rules = rules;
        this.bookings = bookings;
        this.clock = clock;
    }

    /**
     * {@code ?date=YYYY-MM-DD} for one day, otherwise everything from today on.
     * {@code ?status=PENDING} etc. narrows either. 200 {@code {"bookings": [...]}}.
     */
    @GetMapping(PATH)
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String date,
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
        return ResponseEntity.ok(Map.of("bookings", rows.stream().map(View::of).toList()));
    }

    /** A phone or walk-in booking, saved as CONFIRMED. 201 with the booking, or 400 {@code {"errors": …}}. */
    @PostMapping(PATH)
    public ResponseEntity<Map<String, Object>> create(@RequestBody StaffBookingRequest request) {
        if (request.status() != null) {
            return errors(Map.of("status", "New bookings are always confirmed."));
        }
        StaffBookingRules.Result result = rules.check(request, null);
        if (!result.ok()) {
            return errors(result.errors());
        }
        UUID id = bookings.insertStaff(result.valid());
        log.info("Staff booking {} added for {} {} ({} guests)", id, result.valid().date(), result.valid().time(),
                result.valid().partySize());
        return ResponseEntity.created(URI.create(PATH + "/" + id))
                .body(Map.of("booking", View.of(bookings.find(id).orElseThrow())));
    }

    /**
     * Accept a booking request. Its own action, not a PATCH, because it will
     * email the guest (requirements.md 2.2). Only from PENDING. Repeating it on
     * an already confirmed booking is a harmless 200, so the tablet can retry.
     */
    @PostMapping(PATH + "/{id}:confirm")
    public ResponseEntity<Map<String, Object>> confirm(@PathVariable String id) {
        return decide(id, BookingStatus.CONFIRMED);
    }

    /** Turn a booking request down. Same rules as {@link #confirm}. */
    @PostMapping(PATH + "/{id}:decline")
    public ResponseEntity<Map<String, Object>> decline(@PathVariable String id) {
        return decide(id, BookingStatus.DECLINED);
    }

    private ResponseEntity<Map<String, Object>> decide(String id, BookingStatus decision) {
        Lookup lookup = lookUp(id);
        if (lookup.failure() != null) {
            return lookup.failure();
        }
        BookingRepository.Row stored = lookup.row();
        BookingStatus current = BookingStatus.parse(stored.status());
        if (current == decision) {
            return ResponseEntity.ok(Map.of("booking", View.of(stored)));
        }
        if (current != BookingStatus.PENDING) {
            return errors(Map.of("status", "Only a pending request can be " + label(decision) + ". This one is "
                    + label(current) + "."));
        }
        if (!bookings.update(stored.id(), current, unchanged(stored), decision)) {
            return changedElsewhere();
        }
        log.info("Booking {} {} -> {}", stored.id(), current, decision);
        return ResponseEntity.ok(Map.of("booking", View.of(bookings.find(stored.id()).orElseThrow())));
    }

    /**
     * Edit details and/or set the status to CANCELLED or NO_SHOW (or back to
     * CONFIRMED from NO_SHOW, to undo a mis-tap). Confirming or declining a
     * request uses {@code :confirm} / {@code :decline}. 200 with the booking;
     * 400 field errors; 404 unknown; 409 when another device changed it first,
     * or it's anonymised.
     */
    @PatchMapping(PATH + "/{id}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String id,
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
                return errors(Map.of("status", "Use Confirm to accept a booking request."));
            }
            if (next == BookingStatus.DECLINED && current != BookingStatus.DECLINED) {
                return errors(Map.of("status", "Use Decline to turn a booking request down."));
            }
            if (next != current && !current.canBecome(next)) {
                return errors(Map.of("status", "A " + label(current) + " booking can't be marked "
                        + label(next) + "."));
            }
        }

        StaffBookingRules.Valid valid;
        if (request.changesDetails()) {
            if (!current.editable()) {
                return errors(Map.of("status", "A " + label(current) + " booking can't be changed."));
            }
            StaffBookingRules.Result result = rules.check(merge(stored, request), stored.bookingDate());
            if (!result.ok()) {
                return errors(result.errors());
            }
            valid = result.valid();
        } else {
            valid = unchanged(stored);
        }

        if (!bookings.update(stored.id(), current, valid, next)) {
            return changedElsewhere();
        }
        if (next != current) {
            log.info("Booking {} {} -> {}", stored.id(), current, next);
        } else {
            log.info("Booking {} edited", stored.id());
        }
        return ResponseEntity.ok(Map.of("booking", View.of(bookings.find(stored.id()).orElseThrow())));
    }

    /** The booking, or the response to send instead (404 unknown, 409 anonymised). */
    private record Lookup(BookingRepository.Row row, ResponseEntity<Map<String, Object>> failure) {}

    private Lookup lookUp(String id) {
        Optional<BookingRepository.Row> found = parseId(id).flatMap(bookings::find);
        if (found.isEmpty()) {
            return new Lookup(null, ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", "We couldn't find that booking.")));
        }
        if (found.get().anonymisedAt() != null) {
            return new Lookup(null, conflict("This booking is over a year old and its details have been removed."));
        }
        return new Lookup(found.get(), null);
    }

    /**
     * The details exactly as stored, for a status-only change: kept even if
     * today's rules (say, new opening hours) would no longer accept them.
     */
    private static StaffBookingRules.Valid unchanged(BookingRepository.Row s) {
        return new StaffBookingRules.Valid(s.bookingDate(), s.bookingTime(), s.partySize(), s.guestName(),
                s.guestEmail(), s.guestPhone(), s.notes(), s.tableLabel());
    }

    private static ResponseEntity<Map<String, Object>> changedElsewhere() {
        return conflict("This booking was just changed on another device. Please refresh and try again.");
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

    private static ResponseEntity<Map<String, Object>> errors(Map<String, String> errors) {
        return ResponseEntity.badRequest().body(Map.of("errors", errors));
    }

    private static ResponseEntity<Map<String, Object>> conflict(String message) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", message));
    }
}
