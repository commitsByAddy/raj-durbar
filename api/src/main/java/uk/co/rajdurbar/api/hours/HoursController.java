package uk.co.rajdurbar.api.hours;

import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HoursController {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final HoursRepository hours;

    public HoursController(HoursRepository hours) {
        this.hours = hours;
    }

    /** {@code [{"dayOfWeek":1,"opens":"17:30","closes":"22:30","lastOrdersMins":30}, …]}, Sunday = 0. */
    @GetMapping("/api/public/hours")
    public List<Day> hours() {
        return hours.findAll().stream()
                .map(h -> new Day(h.dayOfWeek(), h.opens().format(HH_MM), h.closes().format(HH_MM), h.lastOrdersMins()))
                .toList();
    }

    public record Day(int dayOfWeek, String opens, String closes, int lastOrdersMins) {}
}
