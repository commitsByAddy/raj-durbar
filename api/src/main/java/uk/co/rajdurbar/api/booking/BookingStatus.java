package uk.co.rajdurbar.api.booking;

/** Booking states (requirements.md 2.2): {@code PENDING → CONFIRMED | DECLINED}, then {@code CANCELLED / NO_SHOW}. */
public enum BookingStatus {
    PENDING, CONFIRMED, DECLINED, CANCELLED, NO_SHOW;

    /** Moves staff can make. NO_SHOW → CONFIRMED undoes a mis-tap on the tablet. */
    public boolean canBecome(BookingStatus next) {
        return switch (this) {
            case PENDING -> next == CONFIRMED || next == DECLINED || next == CANCELLED;
            case CONFIRMED -> next == CANCELLED || next == NO_SHOW;
            case NO_SHOW -> next == CONFIRMED;
            case DECLINED, CANCELLED -> false;
        };
    }

    /** Whether the details (time, party, guest) can still be changed. */
    public boolean editable() {
        return this == PENDING || this == CONFIRMED;
    }

    /** Null for anything that isn't a status name. */
    static BookingStatus parse(String s) {
        if (s == null) {
            return null;
        }
        for (BookingStatus status : values()) {
            if (status.name().equals(s.strip())) {
                return status;
            }
        }
        return null;
    }
}
