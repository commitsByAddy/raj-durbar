package uk.co.rajdurbar.api.booking;

/**
 * Body of {@code POST} and {@code PATCH /api/staff/bookings}. On PATCH, a
 * missing or null field is left as it is, and {@code ""} clears an optional
 * one (email, notes, table).
 *
 * @param date YYYY-MM-DD
 * @param time HH:mm, UK time
 * @param table e.g. "4" or "10 + 11"
 * @param status PATCH only: CANCELLED or NO_SHOW, or CONFIRMED to undo a NO_SHOW.
 *     Confirming or declining a request is {@code POST …/{id}:confirm} or {@code :decline}.
 */
public record StaffBookingRequest(
        String date,
        String time,
        Integer partySize,
        String name,
        String email,
        String phone,
        String notes,
        String table,
        String status) {

    /** Whether anything besides the status is being set. */
    boolean changesDetails() {
        return date != null || time != null || partySize != null || name != null || email != null
                || phone != null || notes != null || table != null;
    }
}
