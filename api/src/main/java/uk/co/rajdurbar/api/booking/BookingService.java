package uk.co.rajdurbar.api.booking;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import uk.co.rajdurbar.api.config.AppProperties;
import uk.co.rajdurbar.api.email.OutboxRepository;

/**
 * Booking changes that email the guest (requirements.md 2.3). Each method saves
 * the change and queues its email in one transaction, so a guest is never told
 * about a change that didn't happen, and every change that happened is emailed
 * (OutboxSender sends it). Controllers do the HTTP checks; this does the writes.
 */
@Service
public class BookingService {

    private final BookingRepository bookings;
    private final OutboxRepository outbox;
    private final Clock clock;
    private final String assetBase;

    @Autowired
    public BookingService(BookingRepository bookings, OutboxRepository outbox, Clock clock, AppProperties props) {
        this(bookings, outbox, clock, props.email().assetBaseUrl());
    }

    /** {@code assetBase}: the website address for the images in the emails. */
    BookingService(BookingRepository bookings, OutboxRepository outbox, Clock clock, String assetBase) {
        this.bookings = bookings;
        this.outbox = outbox;
        this.clock = clock;
        if (assetBase == null || !assetBase.startsWith("https://")) {
            // An empty EMAIL_ASSET_BASE_URL would give a broken header image in every email.
            throw new IllegalArgumentException("app.email.asset-base-url must start with https://, got: " + assetBase);
        }
        this.assetBase = assetBase.replaceAll("/+$", "");
    }

    /** An online request: saved PENDING, "request received" email queued. */
    @Transactional
    public UUID createOnline(BookingRules.Valid b) {
        UUID id = bookings.insertPending(b);
        queue(id, b.email(), BookingEmails.requestReceived(
                new BookingEmails.Details(b.name(), b.date(), b.time(), b.partySize())));
        return id;
    }

    /**
     * A phone or walk-in booking: saved CONFIRMED. If staff typed an email
     * address, the guest gets the "confirmed" email, so they have the details
     * in writing. With no address, nothing is sent. A booking whose time has
     * passed (a walk-in that staff record after the guest sits down) gets no email.
     */
    @Transactional
    public UUID createStaff(StaffBookingRules.Valid b) {
        UUID id = bookings.insertStaff(b);
        if (stillToCome(b)) {
            queue(id, b.email(), BookingEmails.confirmed(details(b), null));
        }
        return id;
    }

    /**
     * Confirms or declines a request that was {@code current} when read, and
     * queues the email with staff's optional {@code message}. False if another
     * device changed it first (nothing saved, nothing queued).
     */
    @Transactional
    public boolean decide(BookingRepository.Row stored, BookingStatus current, BookingStatus decision,
            String message) {
        if (!bookings.update(stored.id(), current, asStored(stored), decision)) {
            return false;
        }
        BookingEmails.Details d = new BookingEmails.Details(stored.guestName(), stored.bookingDate(),
                stored.bookingTime(), stored.partySize());
        queue(stored.id(), stored.guestEmail(), decision == BookingStatus.CONFIRMED
                ? BookingEmails.confirmed(d, message)
                : BookingEmails.declined(d, message));
        return true;
    }

    /**
     * Saves a staff edit and/or status change. Emails the guest when the date,
     * time or party size changed on a booking that's still going ahead. False
     * if another device changed it first.
     */
    @Transactional
    public boolean update(BookingRepository.Row stored, BookingStatus current, StaffBookingRules.Valid b,
            BookingStatus next) {
        if (!bookings.update(stored.id(), current, b, next)) {
            return false;
        }
        boolean moved = !b.date().equals(stored.bookingDate()) || !b.time().equals(stored.bookingTime())
                || b.partySize() != stored.partySize();
        if (moved && next.editable()) {
            queue(stored.id(), b.email(), BookingEmails.changed(details(b), next == BookingStatus.CONFIRMED));
        } else if (next == BookingStatus.CONFIRMED && isBlank(stored.guestEmail()) && !isBlank(b.email())
                && stillToCome(b)) {
            // Staff added an email address to a confirmed phone booking: send the
            // written confirmation now, as for a new staff booking.
            queue(stored.id(), b.email(), BookingEmails.confirmed(details(b), null));
        }
        return true;
    }

    private boolean stillToCome(StaffBookingRules.Valid b) {
        return LocalDateTime.of(b.date(), b.time()).isAfter(LocalDateTime.now(clock));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** What the guest booked, for the email. */
    private static BookingEmails.Details details(StaffBookingRules.Valid b) {
        return new BookingEmails.Details(b.name(), b.date(), b.time(), b.partySize());
    }

    /** The details exactly as stored, for a status-only change. */
    static StaffBookingRules.Valid asStored(BookingRepository.Row s) {
        return new StaffBookingRules.Valid(s.bookingDate(), s.bookingTime(), s.partySize(), s.guestName(),
                s.guestEmail(), s.guestPhone(), s.notes(), s.tableLabel());
    }

    /** Phone bookings may have no email; then there's no one to tell. */
    private void queue(UUID bookingId, String to, BookingEmails.Email email) {
        if (to != null && !to.isBlank()) {
            outbox.add(bookingId, email.kind().name(), to, email.subject(), email.body(),
                    email.html().replace(EmailHtml.ASSET_BASE, assetBase));
        }
    }
}
