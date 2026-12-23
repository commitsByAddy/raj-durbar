package uk.co.rajdurbar.api.offers;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import uk.co.rajdurbar.api.web.Problems;
import uk.co.rajdurbar.api.web.Text;

/**
 * Staff edit the offers in the offers panel (requirements.md 2.4), with start
 * and end dates. Signed-in staff only. The public list ({@link OffersController})
 * shows the offers that run today.
 *
 * <p>PATCH: a missing or null field is left as it is; {@code ""} clears an
 * optional field (terms, startsOn, endsOn).
 */
@RestController
public class StaffOffersController {

    private static final Logger log = LoggerFactory.getLogger(StaffOffersController.class);
    static final String PATH = "/api/staff/offers";

    private final OfferRepository offers;

    public StaffOffersController(OfferRepository offers) {
        this.offers = offers;
    }

    /**
     * @param style ACCENT (gold card) or OUTLINE
     * @param startsOn YYYY-MM-DD; "" for no start date
     * @param endsOn YYYY-MM-DD; "" for no end date
     */
    public record OfferRequest(String badge, String title, String body, String style, String terms, String startsOn,
            String endsOn) {}

    public record Order(List<String> ids) {}

    public record Offer(UUID id, String badge, String title, String body, String style, String terms,
            LocalDate startsOn, LocalDate endsOn) {

        static Offer of(OfferRepository.Row r) {
            return new Offer(r.id(), r.badge(), r.title(), r.body(), r.style().toUpperCase(Locale.UK), r.terms(),
                    r.startsOn(), r.endsOn());
        }
    }

    /** All offers, also past and future ones, in display order. 200 {@code {"offers": [...]}}. */
    @GetMapping(PATH)
    public Map<String, List<Offer>> list() {
        return Map.of("offers", offers.all().stream().map(Offer::of).toList());
    }

    /** New offer at the end. 201 with the offer. */
    @PostMapping(PATH)
    public ResponseEntity<?> add(@RequestBody OfferRequest r) {
        Map<String, String> errors = new LinkedHashMap<>();
        OfferRepository.Row row = check(r, null, errors);
        if (!errors.isEmpty()) {
            return Problems.fields(errors);
        }
        UUID id = offers.insert(row);
        log.info("Offer {} added", id);
        return ResponseEntity.created(URI.create(PATH + "/" + id)).body(Map.of("offer", Offer.of(offers.find(id).orElseThrow())));
    }

    /** 200 with the offer; 404 unknown. */
    @PatchMapping(PATH + "/{id}")
    public ResponseEntity<?> update(@PathVariable String id, @RequestBody OfferRequest r) {
        Optional<OfferRepository.Row> found = parse(id).flatMap(offers::find);
        if (found.isEmpty()) {
            return Problems.notFound("We couldn't find that offer. Please refresh.");
        }
        Map<String, String> errors = new LinkedHashMap<>();
        OfferRepository.Row row = check(r, found.get(), errors);
        if (!errors.isEmpty()) {
            return Problems.fields(errors);
        }
        offers.update(row);
        log.info("Offer {} edited", row.id());
        return ResponseEntity.ok(Map.of("offer", Offer.of(offers.find(row.id()).orElseThrow())));
    }

    /** 204; 404 unknown. */
    @DeleteMapping(PATH + "/{id}")
    public ResponseEntity<?> delete(@PathVariable String id) {
        Optional<OfferRepository.Row> found = parse(id).flatMap(offers::find);
        if (found.isEmpty()) {
            return Problems.notFound("We couldn't find that offer. Please refresh.");
        }
        offers.delete(found.get().id());
        log.info("Offer {} deleted", found.get().id());
        return ResponseEntity.noContent().build();
    }

    /** Puts the offers in the order of {@code ids}, which has every offer once. 200 with the list. */
    @PostMapping(PATH + ":reorder")
    public ResponseEntity<?> reorder(@RequestBody Order body) {
        List<UUID> current = offers.all().stream().map(OfferRepository.Row::id).toList();
        List<UUID> ids = new ArrayList<>();
        for (String s : body == null || body.ids() == null ? List.<String>of() : body.ids()) {
            parse(s).ifPresent(ids::add);
        }
        if (ids.size() != current.size() || !new HashSet<>(ids).equals(new HashSet<>(current))
                || new HashSet<>(ids).size() != ids.size()) {
            return Problems.changedElsewhere("The offers were just changed on another device. Please refresh and try again.");
        }
        offers.order(ids);
        return ResponseEntity.ok(list());
    }

    private static OfferRepository.Row check(OfferRequest r, OfferRepository.Row stored, Map<String, String> errors) {
        boolean adding = stored == null;
        String badge = Text.required(r.badge(), adding ? null : stored.badge(), 40, "badge",
                "Please enter a short badge, for example \"Every day\".", errors);
        String title = Text.required(r.title(), adding ? null : stored.title(), 80, "title", "Please enter a title.", errors);
        String body = Text.required(r.body(), adding ? null : stored.body(), 300, "body", "Please describe the offer.", errors);
        String terms = Text.optional(r.terms(), adding ? null : stored.terms(), 300, "terms", errors);
        String style = adding ? "outline" : stored.style();
        if (r.style() != null) {
            style = switch (r.style().strip().toUpperCase(Locale.UK)) {
                case "ACCENT" -> "accent";
                case "OUTLINE" -> "outline";
                default -> {
                    errors.put("style", "Choose Accent or Outline.");
                    yield style;
                }
            };
        }
        LocalDate startsOn = date(r.startsOn(), adding ? null : stored.startsOn(), "startsOn", errors);
        LocalDate endsOn = date(r.endsOn(), adding ? null : stored.endsOn(), "endsOn", errors);
        if (startsOn != null && endsOn != null && endsOn.isBefore(startsOn)) {
            errors.put("endsOn", "The end date must be on or after the start date.");
        }
        return new OfferRepository.Row(adding ? null : stored.id(), badge, title, body, style, terms, startsOn, endsOn,
                adding ? 0 : stored.sortOrder());
    }

    private static LocalDate date(String value, LocalDate current, String field, Map<String, String> errors) {
        if (value == null) {
            return current;
        }
        if (value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            errors.put(field, "Please choose a date.");
            return current;
        }
    }

    private static Optional<UUID> parse(String id) {
        try {
            return id == null ? Optional.empty() : Optional.of(UUID.fromString(id.strip()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** The offer table, for the staff screen. */
    @Repository
    public static class OfferRepository {

        public record Row(UUID id, String badge, String title, String body, String style, String terms,
                LocalDate startsOn, LocalDate endsOn, int sortOrder) {}

        private static final String COLUMNS = "id, badge, title, body, style, terms, starts_on, ends_on, sort_order";

        private final JdbcClient jdbc;

        public OfferRepository(JdbcClient jdbc) {
            this.jdbc = jdbc;
        }

        public List<Row> all() {
            return jdbc.sql("select " + COLUMNS + " from offer order by sort_order, title, id").query(Row.class).list();
        }

        public Optional<Row> find(UUID id) {
            return jdbc.sql("select " + COLUMNS + " from offer where id = ?").param(id).query(Row.class).optional();
        }

        public UUID insert(Row r) {
            return jdbc.sql("""
                    insert into offer (badge, title, body, style, terms, starts_on, ends_on, sort_order)
                    values (:badge, :title, :body, :style, :terms, :starts, :ends,
                            (select coalesce(max(sort_order), 0) + 1 from offer))
                    returning id""")
                    .param("badge", r.badge()).param("title", r.title()).param("body", r.body())
                    .param("style", r.style()).param("terms", r.terms())
                    .param("starts", r.startsOn()).param("ends", r.endsOn())
                    .query(UUID.class).single();
        }

        public void update(Row r) {
            jdbc.sql("""
                    update offer set badge = :badge, title = :title, body = :body, style = :style, terms = :terms,
                           starts_on = :starts, ends_on = :ends
                    where id = :id""")
                    .param("id", r.id()).param("badge", r.badge()).param("title", r.title()).param("body", r.body())
                    .param("style", r.style()).param("terms", r.terms())
                    .param("starts", r.startsOn()).param("ends", r.endsOn())
                    .update();
        }

        public void delete(UUID id) {
            jdbc.sql("delete from offer where id = ?").param(id).update();
        }

        @Transactional
        public void order(List<UUID> ids) {
            for (int i = 0; i < ids.size(); i++) {
                jdbc.sql("update offer set sort_order = ? where id = ?").params(i, ids.get(i)).update();
            }
        }
    }
}
