package uk.co.rajdurbar.api.booking;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import uk.co.rajdurbar.api.web.Problems;

@RestController
public class BookingController {

    private static final Logger log = LoggerFactory.getLogger(BookingController.class);

    private final BookingRules rules;
    private final BookingRepository bookings;

    public BookingController(BookingRules rules, BookingRepository bookings) {
        this.rules = rules;
        this.bookings = bookings;
    }

    /**
     * 201 {@code {"id": "…", "status": "PENDING"}}, or a 400 problem detail with
     * {@code "errors": {"field": "message"}}.
     * Guest details are never logged (hld.md 3.4); log lines use the booking id only.
     */
    @PostMapping("/api/bookings")
    public ResponseEntity<?> create(@RequestBody BookingRequest request) {
        if (request.website() != null && !request.website().isBlank()) {
            // Honeypot filled in: almost certainly a bot. Look successful, save nothing.
            log.info("Booking request dropped: honeypot field filled");
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", UUID.randomUUID(), "status", "PENDING"));
        }
        BookingRules.Result result = rules.check(request);
        if (!result.ok()) {
            return Problems.fields(result.errors());
        }
        UUID id = bookings.insertPending(result.valid());
        log.info("Booking {} received for {} {} ({} guests)", id, result.valid().date(), result.valid().time(),
                result.valid().partySize());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id, "status", "PENDING"));
    }
}
