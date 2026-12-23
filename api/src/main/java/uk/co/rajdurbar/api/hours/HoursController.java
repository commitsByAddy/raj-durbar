package uk.co.rajdurbar.api.hours;

import java.time.format.DateTimeFormatter;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HoursController {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final HoursRepository hours;
    private final Clock clock;

    public HoursController(HoursRepository hours, Clock clock) {
        this.hours = hours;
        this.clock = clock;
    }

    /** {@code [{"dayOfWeek":1,"opens":"17:30","closes":"22:30","lastOrdersMins":30}, …]}, Sunday = 0. */
    @GetMapping("/api/public/hours")
    public List<Day> hours() {
        return hours.findAll().stream()
                .map(h -> new Day(h.dayOfWeek(), h.opens().format(HH_MM), h.closes().format(HH_MM), h.lastOrdersMins()))
                .toList();
    }

    public record Day(int dayOfWeek, String opens, String closes, int lastOrdersMins) {}

    /**
     * Special hours in the next 60 days, for the website (for example "Closed on
     * Christmas Day"). 200 {@code {"specialHours": [{"date", "closed", "opens", "closes", "note"}]}}.
     */
    @GetMapping("/api/public/special-hours")
    public Map<String, List<StaffHoursController.Special>> special() {
        LocalDate today = LocalDate.now(clock);
        return Map.of("specialHours",
                hours.special(today, today.plusDays(60)).stream().map(StaffHoursController.Special::of).toList());
    }
}
