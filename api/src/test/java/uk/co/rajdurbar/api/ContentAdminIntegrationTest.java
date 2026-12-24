package uk.co.rajdurbar.api;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;

/**
 * Staff content admin against a real PostgreSQL (Testcontainers): menu,
 * weekly hours, special hours and offers, and that the public endpoints and
 * the booking rules show each change. A separate database from
 * {@link ApiIntegrationTest}, because these tests change the seeded menu and hours.
 */
@SpringBootTest(properties = {
        "app.origin-verify-secret=test-secret",
        "app.email.poll-interval=1h",
        // "correct horse battery staple"
        "app.staff.password-hash=$argon2id$v=19$m=19456,t=2,p=1$4xvObkP2Rq+8sDCpNSD+4A$aYzcAT54CCrLv9XVmF/m501GZXO2EdDSjYSyHzMRAUU",
        // No calls to Have I Been Pwned from tests.
        "app.staff.pwned-check=false",
})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ContentAdminIntegrationTest.FixedClock.class})
@EnabledIf("dockerAvailable")
class ContentAdminIntegrationTest {

    static boolean dockerAvailable() {
        return DockerClientFactory.instance().isDockerAvailable();
    }

    /** Thursday 3 Dec 2026, 9 am UK time. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            ZoneId uk = ZoneId.of("Europe/London");
            return Clock.fixed(ZonedDateTime.of(2026, 12, 3, 9, 0, 0, 0, uk).toInstant(), uk);
        }
    }

    private static final String STAFF_COOKIE = "__Host-rd_staff";
    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    @Autowired
    MockMvc mvc;

    private static MockHttpServletRequestBuilder viaCloudFront(MockHttpServletRequestBuilder req) {
        return req.header("X-Origin-Verify", "test-secret")
                .header("X-Forwarded-For", "198.51.100." + NEXT_IP.getAndIncrement() + ", 130.176.0.1");
    }

    private String signIn() throws Exception {
        return mvc.perform(viaCloudFront(post("/api/staff/login"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"correct horse battery staple\"}"))
                .andExpect(status().isNoContent())
                .andReturn().getResponse().getCookie(STAFF_COOKIE).getValue();
    }

    private ResultActions staff(MockHttpServletRequestBuilder req, String token, String body) throws Exception {
        req = viaCloudFront(req).cookie(new Cookie(STAFF_COOKIE, token));
        if (body != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(req);
    }

    private ResultActions publicGet(String path) throws Exception {
        return mvc.perform(viaCloudFront(get(path)));
    }

    private static String id(ResultActions r, String path) throws Exception {
        String json = r.andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(json, path);
    }

    @Test
    void contentAdminNeedsASignedInStaffSession() throws Exception {
        for (String path : new String[] {"/api/staff/menu-sections", "/api/staff/opening-hours",
                "/api/staff/special-hours", "/api/staff/offers"}) {
            mvc.perform(viaCloudFront(get(path))).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void staffAddEditHideAndOrderDishesAndThePublicMenuFollows() throws Exception {
        String token = signIn();
        staff(get("/api/staff/menu-sections"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuSections[0].items[0].id").exists());

        ResultActions added = staff(post("/api/staff/menu-sections"), token, """
                {"name":"Winter Specials","blurb":"Only in December."}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.menuSection.slug", is("winter-specials")))
                .andExpect(jsonPath("$.menuSection.shortLabel", is("Winter Specials")));
        String section = id(added, "$.menuSection.id");

        String first = id(staff(post("/api/staff/menu-items"), token, """
                {"sectionId":"%s","name":"Goat Curry","description":"Slow-cooked.","price":"13.5","spice":"HOT","chefsPick":true}"""
                .formatted(section))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.menuItem.price", is("13.50")))
                .andExpect(jsonPath("$.menuItem.spice", is("HOT")))
                .andExpect(jsonPath("$.menuItem.allergens", is("Ask staff about allergens")))
                .andExpect(jsonPath("$.menuItem.visible", is(true))), "$.menuItem.id");
        String second = id(staff(post("/api/staff/menu-items"), token, """
                {"sectionId":"%s","name":"Momo Soup","price":"£7"}""".formatted(section))
                .andExpect(status().isCreated()), "$.menuItem.id");

        publicGet("/api/public/menu")
                .andExpect(jsonPath("$.sections[?(@.id == 'winter-specials')].items[*].name", hasItem("Goat Curry")))
                .andExpect(jsonPath("$.sections[?(@.id == 'winter-specials')].items[0].spice", hasItem("Hot")));

        // Bad input is a field error.
        staff(post("/api/staff/menu-items"), token, """
                {"sectionId":"%s","name":"","price":"lots","spice":"MILD"}""".formatted(section))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.price").exists())
                .andExpect(jsonPath("$.errors.spice").exists());

        // Hide one, clear the other's price, and put them the other way round.
        staff(patch("/api/staff/menu-items/" + first), token, "{\"visible\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.menuItem.visible", is(false)));
        staff(patch("/api/staff/menu-items/" + second), token, "{\"price\":\"\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.menuItem.price", nullValue()));
        staff(post("/api/staff/menu-items:reorder"), token, """
                {"sectionId":"%s","ids":["%s","%s"]}""".formatted(section, second, first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuSection.items[0].name", is("Momo Soup")));
        publicGet("/api/public/menu")
                .andExpect(jsonPath("$.sections[?(@.id == 'winter-specials')].items[*].name", not(hasItem("Goat Curry"))));

        // A section with dishes can't be deleted; an empty one can.
        staff(delete("/api/staff/menu-sections/" + section), token, null).andExpect(status().isBadRequest());
        staff(delete("/api/staff/menu-items/" + first), token, null).andExpect(status().isNoContent());
        staff(delete("/api/staff/menu-items/" + second), token, null).andExpect(status().isNoContent());
        staff(delete("/api/staff/menu-sections/" + section), token, null).andExpect(status().isNoContent());
        staff(delete("/api/staff/menu-sections/" + section), token, null).andExpect(status().isNotFound());
    }

    @Test
    void weeklyHoursChangeThePublicHoursAndTheBookingRules() throws Exception {
        String token = signIn();
        staff(get("/api/staff/opening-hours"), token, null)
                .andExpect(jsonPath("$.days", hasSize(7)))
                .andExpect(jsonPath("$.days[1].opens", is("17:30")));

        staff(put("/api/staff/opening-hours"), token, """
                {"days":[{"dayOfWeek":0,"open":true,"opens":"17:00","closes":"10:00"}]}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.days").exists())
                .andExpect(jsonPath("$.errors['days.0']").exists());

        // Closed on Mondays from now on.
        staff(put("/api/staff/opening-hours"), token, """
                {"days":[
                  {"dayOfWeek":0,"open":true,"opens":"17:00","closes":"22:00"},
                  {"dayOfWeek":1,"open":false},
                  {"dayOfWeek":2,"open":true,"opens":"17:30","closes":"22:30"},
                  {"dayOfWeek":3,"open":true,"opens":"17:30","closes":"22:30"},
                  {"dayOfWeek":4,"open":true,"opens":"17:30","closes":"22:30"},
                  {"dayOfWeek":5,"open":true,"opens":"17:00","closes":"23:00"},
                  {"dayOfWeek":6,"open":true,"opens":"17:00","closes":"23:30","lastOrdersMins":45}]}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[1].open", is(false)))
                .andExpect(jsonPath("$.days[6].closes", is("23:30")));
        publicGet("/api/public/hours").andExpect(jsonPath("$", hasSize(6)));
        // Monday 7 December.
        staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-07","time":"19:00","partySize":2,"name":"Monday Guest","phone":"07700 900200"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.date", is("We're closed that day.")));
    }

    @Test
    void specialHoursCloseADayAndShowOnThePublicSite() throws Exception {
        String token = signIn();
        staff(put("/api/staff/special-hours/2026-12-25"), token, """
                {"closed":true,"note":"Christmas Day"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialHours.closed", is(true)));
        staff(put("/api/staff/special-hours/2026-12-31"), token, """
                {"closed":false,"opens":"18:00","closes":"23:59","note":"New Year's Eve"}""")
                .andExpect(status().isOk());
        staff(put("/api/staff/special-hours/2026-12-01"), token, "{\"closed\":true}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.date").exists());
        staff(put("/api/staff/special-hours/2026-12-30"), token, "{\"closed\":false,\"opens\":\"20:00\",\"closes\":\"18:00\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.closes").exists());

        publicGet("/api/public/special-hours")
                .andExpect(jsonPath("$.specialHours[0].date", is("2026-12-25")))
                .andExpect(jsonPath("$.specialHours[0].note", is("Christmas Day")))
                .andExpect(jsonPath("$.specialHours[1].closes", is("23:59")));

        // A booking made before the day is closed: staff see it in the answer, and can still edit it.
        staff(put("/api/staff/special-hours/2026-12-24"), token, "{\"closed\":false,\"opens\":\"17:00\",\"closes\":\"22:00\"}")
                .andExpect(jsonPath("$.bookingsOutsideHours", is(0)));
        String eve = id(staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-24","time":"19:00","partySize":2,"name":"Eve Guest","phone":"07700 900203"}""")
                .andExpect(status().isCreated()), "$.booking.id");
        staff(put("/api/staff/special-hours/2026-12-24"), token, "{\"closed\":true}")
                .andExpect(jsonPath("$.bookingsOutsideHours", is(1)));
        staff(patch("/api/staff/bookings/" + eve), token, "{\"notes\":\"Called to say we are closed\"}")
                .andExpect(status().isOk());

        // Christmas Day (a Friday, usually open) refuses bookings; New Year's Eve takes them late.
        staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-25","time":"19:00","partySize":2,"name":"Xmas Guest","phone":"07700 900201"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.date", is("We're closed that day.")));
        staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-31","time":"23:00","partySize":2,"name":"Late Guest","phone":"07700 900202"}""")
                .andExpect(status().isCreated());

        staff(delete("/api/staff/special-hours/2026-12-25"), token, null).andExpect(status().isNoContent());
        staff(delete("/api/staff/special-hours/2026-12-25"), token, null).andExpect(status().isNotFound());
    }

    @Test
    void offersWithDatesShowOnlyWhileTheyRun() throws Exception {
        String token = signIn();
        String current = id(staff(post("/api/staff/offers"), token, """
                {"badge":"This week","title":"Free poppadoms","body":"With every meal.","style":"ACCENT","endsOn":"2026-12-10"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.offer.style", is("ACCENT"))), "$.offer.id");
        String later = id(staff(post("/api/staff/offers"), token, """
                {"badge":"January","title":"Lunch deal","body":"Two courses.","startsOn":"2027-01-04"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.offer.style", is("OUTLINE"))), "$.offer.id");
        staff(post("/api/staff/offers"), token, """
                {"badge":"x","title":"x","body":"x","startsOn":"2026-12-10","endsOn":"2026-12-01"}""")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.endsOn").exists());

        publicGet("/api/public/offers")
                .andExpect(jsonPath("$[*].title", hasItem("Free poppadoms")))
                .andExpect(jsonPath("$[*].title", not(hasItem("Lunch deal"))));

        staff(patch("/api/staff/offers/" + later), token, "{\"startsOn\":\"\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.offer.startsOn", nullValue()));
        publicGet("/api/public/offers").andExpect(jsonPath("$[*].title", hasItem("Lunch deal")));

        staff(delete("/api/staff/offers/" + current), token, null).andExpect(status().isNoContent());
        staff(delete("/api/staff/offers/" + later), token, null).andExpect(status().isNoContent());
        publicGet("/api/public/offers").andExpect(jsonPath("$[*].title", not(hasItem("Free poppadoms"))));
    }
}
