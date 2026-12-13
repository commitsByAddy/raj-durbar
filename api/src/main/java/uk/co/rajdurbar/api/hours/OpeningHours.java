package uk.co.rajdurbar.api.hours;

import java.time.LocalTime;

/**
 * One day's hours.
 *
 * @param dayOfWeek 0 = Sunday … 6 = Saturday (same as the website)
 */
public record OpeningHours(int dayOfWeek, LocalTime opens, LocalTime closes, int lastOrdersMins) {

    /** {@link java.time.DayOfWeek} (Monday = 1 … Sunday = 7) to our numbering. */
    public static int dayNumber(java.time.DayOfWeek day) {
        return day.getValue() % 7;
    }
}
