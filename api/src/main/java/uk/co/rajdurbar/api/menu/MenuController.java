package uk.co.rajdurbar.api.menu;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public menu, in the same shape as the website's fallback
 * ({@code web/src/data/menu.json}), so the site can swap one for the other.
 */
@RestController
public class MenuController {

    private final JdbcClient jdbc;

    public MenuController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/public/menu")
    public Menu menu() {
        Map<UUID, Section> sections = new LinkedHashMap<>();
        jdbc.sql("""
                select id, slug, name, short_label, blurb, price_strip
                from menu_section order by sort_order, name""")
                .query(rs -> {
                    sections.put(rs.getObject("id", UUID.class), new Section(
                            rs.getString("slug"), rs.getString("name"), rs.getString("short_label"),
                            rs.getString("blurb"), rs.getString("price_strip"), new ArrayList<>()));
                });
        jdbc.sql("""
                select section_id, name, description, price, spice, chefs_pick, allergens
                from menu_item where visible order by sort_order, name""")
                .query(rs -> {
                    Section s = sections.get(rs.getObject("section_id", UUID.class));
                    if (s != null) {
                        s.items().add(new Item(
                                rs.getString("name"), formatPrice(rs.getBigDecimal("price")),
                                rs.getString("description"), rs.getString("spice"),
                                rs.getBoolean("chefs_pick"), rs.getString("allergens")));
                    }
                });
        return new Menu(List.copyOf(sections.values()));
    }

    static String formatPrice(BigDecimal price) {
        return price == null ? null : "£" + price.setScale(2);
    }

    public record Menu(List<Section> sections) {}

    /** {@code id} is the slug, used as the page anchor. Field names match menu.json. */
    public record Section(
            String id, String name, @JsonProperty("short") String shortLabel, String blurb, String prices,
            List<Item> items) {}

    public record Item(String name, String price, String desc, String spice, boolean pick, String allergens) {}
}
