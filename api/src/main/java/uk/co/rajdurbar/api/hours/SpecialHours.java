package uk.co.rajdurbar.api.hours;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Hours for one date that are not the usual weekly hours.
 * {@code opens} and {@code closes} are null on a closed day.
 */
public record SpecialHours(LocalDate day, LocalTime opens, LocalTime closes, String note) {

    public boolean closed() {
        return opens == null;
    }
}
