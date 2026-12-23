package uk.co.rajdurbar.api.menu;

import java.math.BigDecimal;
import java.net.URI;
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
 * Staff edit the menu (requirements.md 2.4): sections, dishes, prices, spice,
 * chef's picks, allergens, show/hide and order. Signed-in staff only. The public
 * menu ({@link MenuController}) reads the same tables, so a change shows at once.
 *
 * <p>PATCH: a missing or null field is left as it is; {@code ""} clears an
 * optional text field (blurb, prices, description, price, spice).
 */
@RestController
public class StaffMenuController {

    private static final Logger log = LoggerFactory.getLogger(StaffMenuController.class);

    static final String SECTIONS = "/api/staff/menu-sections";
    static final String ITEMS = "/api/staff/menu-items";
    static final String DEFAULT_ALLERGENS = "Ask staff about allergens";

    private final MenuRepository menu;

    public StaffMenuController(MenuRepository menu) {
        this.menu = menu;
    }

    public record SectionRequest(String name, String shortLabel, String blurb, String prices) {}

    /**
     * @param price pounds and pence, for example "12.50"; "" for no price (the section's price line applies)
     * @param spice MEDIUM, HOT or VERY_HOT; "" for not spicy
     */
    public record ItemRequest(String sectionId, String name, String description, String price, String spice,
            Boolean chefsPick, String allergens, Boolean visible) {}

    public record Order(List<String> ids) {}

    public record ItemOrder(String sectionId, List<String> ids) {}

    public record Section(UUID id, String slug, String name, String shortLabel, String blurb, String prices,
            List<Item> items) {}

    public record Item(UUID id, UUID sectionId, String name, String description, String price, String spice,
            boolean chefsPick, String allergens, boolean visible) {

        static Item of(MenuRepository.ItemRow r) {
            return new Item(r.id(), r.sectionId(), r.name(), r.description(),
                    r.price() == null ? null : r.price().setScale(2).toPlainString(), Spice.toApi(r.spice()),
                    r.chefsPick(), r.allergens(), r.visible());
        }
    }

    /** The whole menu with hidden dishes, in display order. 200 {@code {"menuSections": [...]}}. */
    @GetMapping(SECTIONS)
    public Map<String, List<Section>> list() {
        Map<UUID, List<Item>> items = new LinkedHashMap<>();
        for (MenuRepository.ItemRow r : menu.items()) {
            items.computeIfAbsent(r.sectionId(), k -> new ArrayList<>()).add(Item.of(r));
        }
        return Map.of("menuSections", menu.sections().stream()
                .map(s -> section(s, items.getOrDefault(s.id(), List.of())))
                .toList());
    }

    /** New section at the end of the menu. 201 with the section. */
    @PostMapping(SECTIONS)
    public ResponseEntity<?> addSection(@RequestBody SectionRequest r) {
        Map<String, String> errors = new LinkedHashMap<>();
        String name = Text.required(r.name(), null, 80, "name", "Please enter a name for the section.", errors);
        String shortLabel = Text.required(r.shortLabel(), name, 30, "shortLabel", "Please enter a short label.", errors);
        String blurb = Text.optional(r.blurb(), null, 500, "blurb", errors);
        String prices = Text.optional(r.prices(), null, 200, "prices", errors);
        if (!errors.isEmpty()) {
            return Problems.fields(errors);
        }
        UUID id = menu.insertSection(uniqueSlug(name), name, shortLabel, blurb, prices);
        log.info("Menu section {} added", id);
        return ResponseEntity.created(URI.create(SECTIONS + "/" + id))
                .body(Map.of("menuSection", section(menu.section(id).orElseThrow(), List.of())));
    }

    /** 200 with the section; 404 unknown. The slug (the page anchor) stays the same. */
    @PatchMapping(SECTIONS + "/{id}")
    public ResponseEntity<?> updateSection(@PathVariable String id, @RequestBody SectionRequest r) {
        Optional<MenuRepository.SectionRow> found = parse(id).flatMap(menu::section);
        if (found.isEmpty()) {
            return Problems.notFound("We couldn't find that menu section. Please refresh.");
        }
        MenuRepository.SectionRow s = found.get();
        Map<String, String> errors = new LinkedHashMap<>();
        String name = Text.required(r.name(), s.name(), 80, "name", "Please enter a name for the section.", errors);
        String shortLabel = Text.required(r.shortLabel(), s.shortLabel(), 30, "shortLabel", "Please enter a short label.", errors);
        String blurb = Text.optional(r.blurb(), s.blurb(), 500, "blurb", errors);
        String prices = Text.optional(r.prices(), s.priceStrip(), 200, "prices", errors);
        if (!errors.isEmpty()) {
            return Problems.fields(errors);
        }
        menu.updateSection(new MenuRepository.SectionRow(s.id(), s.slug(), name, shortLabel, blurb, prices, s.sortOrder()));
        log.info("Menu section {} edited", s.id());
        return ResponseEntity.ok(Map.of("menuSection", sectionWithItems(s.id())));
    }

    /** 204. Only an empty section can be deleted, so dishes are never lost by mistake. */
    @DeleteMapping(SECTIONS + "/{id}")
    public ResponseEntity<?> deleteSection(@PathVariable String id) {
        Optional<MenuRepository.SectionRow> found = parse(id).flatMap(menu::section);
        if (found.isEmpty()) {
            return Problems.notFound("We couldn't find that menu section. Please refresh.");
        }
        if (menu.countItems(found.get().id()) > 0) {
            return Problems.notAllowedNow("section", "Move or delete the dishes in this section first.");
        }
        menu.deleteSection(found.get().id());
        log.info("Menu section {} deleted", found.get().id());
        return ResponseEntity.noContent().build();
    }

    /** Puts the sections in the order of {@code ids}, which has every section once. 200 with the menu. */
    @PostMapping(SECTIONS + ":reorder")
    public ResponseEntity<?> orderSections(@RequestBody Order body) {
        List<UUID> current = menu.sections().stream().map(MenuRepository.SectionRow::id).toList();
        List<UUID> ids = sameSet(body == null ? null : body.ids(), current);
        if (ids == null) {
            return Problems.changedElsewhere("The menu was just changed on another device. Please refresh and try again.");
        }
        menu.orderSections(ids);
        return ResponseEntity.ok(list());
    }

    /** New dish at the end of its section. 201 with the dish. */
    @PostMapping(ITEMS)
    public ResponseEntity<?> addItem(@RequestBody ItemRequest r) {
        Map<String, String> errors = new LinkedHashMap<>();
        MenuRepository.ItemRow item = check(r, null, errors);
        if (!errors.isEmpty()) {
            return Problems.fields(errors);
        }
        UUID id = menu.insertItem(item);
        log.info("Menu item {} added", id);
        return ResponseEntity.created(URI.create(ITEMS + "/" + id))
                .body(Map.of("menuItem", Item.of(menu.item(id).orElseThrow())));
    }

    /** 200 with the dish; 404 unknown. A dish moved to another section goes to its end. */
    @PatchMapping(ITEMS + "/{id}")
    public ResponseEntity<?> updateItem(@PathVariable String id, @RequestBody ItemRequest r) {
        Optional<MenuRepository.ItemRow> found = parse(id).flatMap(menu::item);
        if (found.isEmpty()) {
            return Problems.notFound("We couldn't find that dish. Please refresh.");
        }
        Map<String, String> errors = new LinkedHashMap<>();
        MenuRepository.ItemRow item = check(r, found.get(), errors);
        if (!errors.isEmpty()) {
            return Problems.fields(errors);
        }
        menu.updateItem(item, !item.sectionId().equals(found.get().sectionId()));
        log.info("Menu item {} edited", item.id());
        return ResponseEntity.ok(Map.of("menuItem", Item.of(menu.item(item.id()).orElseThrow())));
    }

    /** 204; 404 unknown. To take a dish off the menu for a while, set {@code visible} to false instead. */
    @DeleteMapping(ITEMS + "/{id}")
    public ResponseEntity<?> deleteItem(@PathVariable String id) {
        Optional<MenuRepository.ItemRow> found = parse(id).flatMap(menu::item);
        if (found.isEmpty()) {
            return Problems.notFound("We couldn't find that dish. Please refresh.");
        }
        menu.deleteItem(found.get().id());
        log.info("Menu item {} deleted", found.get().id());
        return ResponseEntity.noContent().build();
    }

    /** Puts the dishes of one section in the order of {@code ids}, which has each of them once. 200 with the section. */
    @PostMapping(ITEMS + ":reorder")
    public ResponseEntity<?> orderItems(@RequestBody ItemOrder body) {
        Optional<MenuRepository.SectionRow> section = parse(body == null ? null : body.sectionId()).flatMap(menu::section);
        if (section.isEmpty()) {
            return Problems.notFound("We couldn't find that menu section. Please refresh.");
        }
        List<UUID> current = menu.items().stream().filter(i -> i.sectionId().equals(section.get().id()))
                .map(MenuRepository.ItemRow::id).toList();
        List<UUID> ids = sameSet(body.ids(), current);
        if (ids == null) {
            return Problems.changedElsewhere("The menu was just changed on another device. Please refresh and try again.");
        }
        menu.orderItems(section.get().id(), ids);
        return ResponseEntity.ok(Map.of("menuSection", sectionWithItems(section.get().id())));
    }

    /** The request laid over {@code stored} (null when adding), checked. Errors go into {@code errors}. */
    private MenuRepository.ItemRow check(ItemRequest r, MenuRepository.ItemRow stored, Map<String, String> errors) {
        boolean adding = stored == null;
        UUID sectionId = adding ? null : stored.sectionId();
        if (r.sectionId() != null || adding) {
            Optional<MenuRepository.SectionRow> section = parse(r.sectionId()).flatMap(menu::section);
            if (section.isEmpty()) {
                errors.put("sectionId", "Please choose a section.");
            } else {
                sectionId = section.get().id();
            }
        }
        String name = Text.required(r.name(), adding ? null : stored.name(), 100, "name", "Please enter the dish name.", errors);
        String description = Text.optional(r.description(), adding ? null : stored.description(), 500, "description", errors);
        BigDecimal price = adding ? null : stored.price();
        if (r.price() != null) {
            price = Price.parse(r.price());
            if (price == null && !r.price().isBlank()) {
                errors.put("price", "Please write the price like 12.50, or leave it empty.");
            }
        }
        String spice = adding ? null : stored.spice();
        if (r.spice() != null) {
            if (r.spice().isBlank()) {
                spice = null;
            } else {
                spice = Spice.fromApi(r.spice());
                if (spice == null) {
                    errors.put("spice", "Choose Medium, Hot, Very hot, or not spicy.");
                }
            }
        }
        String allergens = Text.required(r.allergens(), adding ? DEFAULT_ALLERGENS : stored.allergens(), 200,
                "allergens", "Please enter the allergen information, or \"" + DEFAULT_ALLERGENS + "\".", errors);
        boolean pick = r.chefsPick() != null ? r.chefsPick() : !adding && stored.chefsPick();
        boolean visible = r.visible() != null ? r.visible() : adding || stored.visible();
        return new MenuRepository.ItemRow(adding ? null : stored.id(), sectionId, name, description, price, spice,
                pick, allergens, visible, adding ? 0 : stored.sortOrder());
    }

    private Section sectionWithItems(UUID id) {
        MenuRepository.SectionRow s = menu.section(id).orElseThrow();
        return section(s, menu.items().stream().filter(i -> i.sectionId().equals(id)).map(Item::of).toList());
    }

    private static Section section(MenuRepository.SectionRow s, List<Item> items) {
        return new Section(s.id(), s.slug(), s.name(), s.shortLabel(), s.blurb(), s.priceStrip(), items);
    }

    /** "Indian Classics" → "indian-classics", with -2, -3 … if taken. The slug is the anchor on /menu. */
    private String uniqueSlug(String name) {
        String base = name.toLowerCase(Locale.UK).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.isEmpty()) {
            base = "section";
        }
        String slug = base;
        for (int n = 2; menu.slugTaken(slug); n++) {
            slug = base + "-" + n;
        }
        return slug;
    }

    /** {@code ids} as UUIDs if they are exactly {@code current} in some order, otherwise null. */
    private static List<UUID> sameSet(List<String> ids, List<UUID> current) {
        if (ids == null || ids.size() != current.size()) {
            return null;
        }
        List<UUID> out = new ArrayList<>();
        for (String s : ids) {
            Optional<UUID> id = parse(s);
            if (id.isEmpty()) {
                return null;
            }
            out.add(id.get());
        }
        return new HashSet<>(out).equals(new HashSet<>(current)) && new HashSet<>(out).size() == out.size() ? out : null;
    }

    static Optional<UUID> parse(String id) {
        try {
            return id == null ? Optional.empty() : Optional.of(UUID.fromString(id.strip()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Spice as the database stores it ("Very hot") and as the API sends it (VERY_HOT). */
    static final class Spice {
        private Spice() {}

        static String toApi(String db) {
            return db == null ? null : db.toUpperCase(Locale.UK).replace(' ', '_');
        }

        static String fromApi(String api) {
            return switch (api.strip().toUpperCase(Locale.UK)) {
                case "MEDIUM" -> "Medium";
                case "HOT" -> "Hot";
                case "VERY_HOT" -> "Very hot";
                default -> null;
            };
        }
    }

    /** Prices as staff type them: "12.50", "12.5", "12", "£12.50". */
    static final class Price {
        private Price() {}

        static BigDecimal parse(String s) {
            String t = s.strip().replace("£", "");
            if (!t.matches("\\d{1,4}(\\.\\d{1,2})?")) {
                return null;
            }
            return new BigDecimal(t).setScale(2);
        }
    }
}
