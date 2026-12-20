package uk.co.rajdurbar.api.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.co.rajdurbar.api.booking.BookingStatus.CANCELLED;
import static uk.co.rajdurbar.api.booking.BookingStatus.CONFIRMED;
import static uk.co.rajdurbar.api.booking.BookingStatus.DECLINED;
import static uk.co.rajdurbar.api.booking.BookingStatus.NO_SHOW;
import static uk.co.rajdurbar.api.booking.BookingStatus.PENDING;

import java.util.EnumSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class BookingStatusTest {

    private static Set<BookingStatus> nextFrom(BookingStatus s) {
        Set<BookingStatus> next = EnumSet.noneOf(BookingStatus.class);
        for (BookingStatus candidate : BookingStatus.values()) {
            if (s.canBecome(candidate)) {
                next.add(candidate);
            }
        }
        return next;
    }

    @Test
    void staffMovesMatchTheRequirements() {
        assertThat(nextFrom(PENDING)).containsExactlyInAnyOrder(CONFIRMED, DECLINED, CANCELLED);
        assertThat(nextFrom(CONFIRMED)).containsExactlyInAnyOrder(CANCELLED, NO_SHOW);
        assertThat(nextFrom(NO_SHOW)).containsExactly(CONFIRMED);
        assertThat(nextFrom(DECLINED)).isEmpty();
        assertThat(nextFrom(CANCELLED)).isEmpty();
    }

    @Test
    void onlyOpenBookingsCanBeEdited() {
        assertThat(EnumSet.allOf(BookingStatus.class).stream().filter(BookingStatus::editable))
                .containsExactlyInAnyOrder(PENDING, CONFIRMED);
    }

    @Test
    void parsesExactNamesOnly() {
        assertThat(BookingStatus.parse(" CONFIRMED ")).isEqualTo(CONFIRMED);
        assertThat(BookingStatus.parse("confirmed")).isNull();
        assertThat(BookingStatus.parse("")).isNull();
        assertThat(BookingStatus.parse(null)).isNull();
    }
}
