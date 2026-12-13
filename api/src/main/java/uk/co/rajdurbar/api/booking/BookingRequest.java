package uk.co.rajdurbar.api.booking;

/**
 * Body of {@code POST /api/bookings}, exactly as the website's booking form
 * sends it (web/src/lib/booking.ts). Fields are strings or nullable so that
 * every problem comes back as a friendly field error, not a parse failure.
 *
 * @param date YYYY-MM-DD
 * @param time HH:mm, 24-hour, UK time
 * @param website honeypot: hidden from people, must be empty
 */
public record BookingRequest(
        String date,
        String time,
        Integer partySize,
        String name,
        String email,
        String phone,
        String notes,
        String website) {}
