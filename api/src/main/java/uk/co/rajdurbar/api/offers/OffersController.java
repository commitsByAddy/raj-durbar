package uk.co.rajdurbar.api.offers;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OffersController {

    private final JdbcClient jdbc;
    private final Clock clock;

    public OffersController(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Offers running today (UK date), in display order. */
    @GetMapping("/api/public/offers")
    public List<Offer> offers() {
        LocalDate today = LocalDate.now(clock);
        return jdbc.sql("""
                select badge, title, body, style, terms, ends_on
                from offer
                where (starts_on is null or starts_on <= :today)
                  and (ends_on is null or ends_on >= :today)
                order by sort_order, title""")
                .param("today", today)
                .query(Offer.class)
                .list();
    }

    /** {@code style} is "accent" or "outline", matching the website's offer cards. */
    public record Offer(String badge, String title, String body, String style, String terms, LocalDate endsOn) {}
}
