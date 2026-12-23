package uk.co.rajdurbar.api.menu;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** The menu tables, for the staff screen. The public menu reads them in {@link MenuController}. */
@Repository
public class MenuRepository {

    public record SectionRow(UUID id, String slug, String name, String shortLabel, String blurb, String priceStrip,
            int sortOrder) {}

    public record ItemRow(UUID id, UUID sectionId, String name, String description, BigDecimal price, String spice,
            boolean chefsPick, String allergens, boolean visible, int sortOrder) {}

    private final JdbcClient jdbc;

    public MenuRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<SectionRow> sections() {
        return jdbc.sql("""
                select id, slug, name, short_label, blurb, price_strip, sort_order
                from menu_section order by sort_order, name, id""")
                .query(SectionRow.class).list();
    }

    /** All dishes, also hidden ones, in display order. */
    public List<ItemRow> items() {
        return jdbc.sql("""
                select id, section_id, name, description, price, spice, chefs_pick, allergens, visible, sort_order
                from menu_item order by sort_order, name, id""")
                .query(ItemRow.class).list();
    }

    public Optional<SectionRow> section(UUID id) {
        return jdbc.sql("""
                select id, slug, name, short_label, blurb, price_strip, sort_order
                from menu_section where id = ?""").param(id).query(SectionRow.class).optional();
    }

    public Optional<ItemRow> item(UUID id) {
        return jdbc.sql("""
                select id, section_id, name, description, price, spice, chefs_pick, allergens, visible, sort_order
                from menu_item where id = ?""").param(id).query(ItemRow.class).optional();
    }

    public boolean slugTaken(String slug) {
        return jdbc.sql("select count(*) from menu_section where slug = ?").param(slug).query(Integer.class).single() > 0;
    }

    /** New sections go at the end. */
    public UUID insertSection(String slug, String name, String shortLabel, String blurb, String priceStrip) {
        return jdbc.sql("""
                insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order)
                values (:slug, :name, :short, :blurb, :prices,
                        (select coalesce(max(sort_order), 0) + 1 from menu_section))
                returning id""")
                .param("slug", slug).param("name", name).param("short", shortLabel)
                .param("blurb", blurb).param("prices", priceStrip)
                .query(UUID.class).single();
    }

    public void updateSection(SectionRow s) {
        jdbc.sql("""
                update menu_section set name = :name, short_label = :short, blurb = :blurb, price_strip = :prices
                where id = :id""")
                .param("id", s.id()).param("name", s.name()).param("short", s.shortLabel())
                .param("blurb", s.blurb()).param("prices", s.priceStrip())
                .update();
    }

    /**
     * Deletes the section only if it has no dishes, in one statement, so a dish
     * that another device adds at the same time is never deleted with it.
     * False if the section has dishes.
     */
    public boolean deleteSectionIfEmpty(UUID id) {
        return jdbc.sql("""
                delete from menu_section s
                where s.id = :id and not exists (select 1 from menu_item i where i.section_id = :id)""")
                .param("id", id).update() > 0;
    }

    /** New dishes go at the end of their section. */
    public UUID insertItem(ItemRow i) {
        return jdbc.sql("""
                insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, visible, sort_order)
                values (:section, :name, :description, :price, :spice, :pick, :allergens, :visible,
                        (select coalesce(max(sort_order), 0) + 1 from menu_item where section_id = :section))
                returning id""")
                .param("section", i.sectionId()).param("name", i.name()).param("description", i.description())
                .param("price", i.price()).param("spice", i.spice()).param("pick", i.chefsPick())
                .param("allergens", i.allergens()).param("visible", i.visible())
                .query(UUID.class).single();
    }

    /** A dish that moves to another section goes to the end of it. */
    public void updateItem(ItemRow i, boolean movedSection) {
        jdbc.sql("""
                update menu_item set section_id = :section, name = :name, description = :description, price = :price,
                       spice = :spice, chefs_pick = :pick, allergens = :allergens, visible = :visible,
                       sort_order = case when :moved
                           then (select coalesce(max(sort_order), 0) + 1 from menu_item where section_id = :section)
                           else sort_order end
                where id = :id""")
                .param("id", i.id()).param("section", i.sectionId()).param("name", i.name())
                .param("description", i.description()).param("price", i.price()).param("spice", i.spice())
                .param("pick", i.chefsPick()).param("allergens", i.allergens()).param("visible", i.visible())
                .param("moved", movedSection)
                .update();
    }

    public void deleteItem(UUID id) {
        jdbc.sql("delete from menu_item where id = ?").param(id).update();
    }

    /** Sets the order of the sections to the order of {@code ids}. */
    @Transactional
    public void orderSections(List<UUID> ids) {
        for (int i = 0; i < ids.size(); i++) {
            jdbc.sql("update menu_section set sort_order = ? where id = ?").params(i + 1, ids.get(i)).update();
        }
    }

    /** Sets the order of the dishes of one section to the order of {@code ids}. */
    @Transactional
    public void orderItems(UUID sectionId, List<UUID> ids) {
        for (int i = 0; i < ids.size(); i++) {
            jdbc.sql("update menu_item set sort_order = ? where id = ? and section_id = ?")
                    .params(i + 1, ids.get(i), sectionId).update();
        }
    }
}
