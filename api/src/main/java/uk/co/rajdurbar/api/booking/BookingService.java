package uk.co.rajdurbar.api.booking;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public BookingService(BookingRepository bookings, OutboxRepository outbox) {
        this.bookings = bookings;
        this.outbox = outbox;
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
     * in writing. With no address, nothing is sent.
     */
    @Transactional
    public UUID createStaff(StaffBookingRules.Valid b) {
        UUID id = bookings.insertStaff(b);
        queue(id, b.email(), BookingEmails.confirmed(
                new BookingEmails.Details(b.name(), b.date(), b.time(), b.partySize()), null));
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
            queue(stored.id(), b.email(), BookingEmails.changed(
                    new BookingEmails.Details(b.name(), b.date(), b.time(), b.partySize()),
                    next == BookingStatus.CONFIRMED));
        }
        return true;
    }

    /** The details exactly as stored, for a status-only change. */
    static StaffBookingRules.Valid asStored(BookingRepository.Row s) {
        return new StaffBookingRules.Valid(s.bookingDate(), s.bookingTime(), s.partySize(), s.guestName(),
                s.guestEmail(), s.guestPhone(), s.notes(), s.tableLabel());
    }

    /** Phone bookings may have no email; then there's no one to tell. */
    private void queue(UUID bookingId, String to, BookingEmails.Email email) {
        if (to != null && !to.isBlank()) {
            outbox.add(bookingId, email.kind().name(), to, email.subject(), email.body(), email.html());
        }
    }
}
