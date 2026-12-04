package uk.co.rajdurbar.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.atomic.AtomicInteger;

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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;

/**
 * Whole app against a real PostgreSQL 17 (Testcontainers): migrations, seed
 * data, endpoints, the CloudFront secret check and the rate limit. Needs
 * Docker; runs in CI, and skips on machines without it.
 */
@SpringBootTest(properties = {
        "app.origin-verify-secret=test-secret",
        "app.booking-rate-limit.max-requests=5",
})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiIntegrationTest.FixedClock.class})
@EnabledIf("dockerAvailable")
class ApiIntegrationTest {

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

    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    /** Through "CloudFront": secret header, and a visitor IP unique to the call site unless given. */
    private static MockHttpServletRequestBuilder viaCloudFront(MockHttpServletRequestBuilder req, String visitorIp) {
        return req.header("X-Origin-Verify", "test-secret")
                .header("X-Forwarded-For", visitorIp + ", 130.176.0.1");
    }

    private static String freshIp() {
        return "203.0.113." + NEXT_IP.getAndIncrement();
    }

    private static final String VALID = """
            {"date":"2026-12-05","time":"19:00","partySize":3,"name":"Sam Patel",
             "email":"sam@example.com","phone":"07700 900123","notes":"High chair please","website":""}""";

    @Test
    void servesTheSeededMenuInTheWebsiteShape() throws Exception {
        mvc.perform(viaCloudFront(get("/api/public/menu"), freshIp()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections", hasSize(11)))
                .andExpect(jsonPath("$.sections[0].id", is("veg-starters")))
                .andExpect(jsonPath("$.sections[0].short", is("Veg starters")))
                .andExpect(jsonPath("$.sections[0].items[0].name", is("Papadoms")))
                .andExpect(jsonPath("$.sections[0].items[0].price", is("£1.00")))
                .andExpect(jsonPath("$.sections[5].prices", is("Vegetarian £8.95 · Chicken £10.95 · Lamb £11.95 · King Prawn £13.95")))
                .andExpect(jsonPath("$.sections[5].items[0].price", nullValue()));
        Integer items = jdbc.sql("select count(*) from menu_item").query(Integer.class).single();
        assertThat(items).isEqualTo(119);
    }

    @Test
    void servesHoursAndCurrentOffers() throws Exception {
        mvc.perform(viaCloudFront(get("/api/public/hours"), freshIp()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[1].opens", is("17:30")))
                .andExpect(jsonPath("$[1].closes", is("22:30")));
        mvc.perform(viaCloudFront(get("/api/public/offers"), freshIp()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title", is("10% off every collection order")))
                .andExpect(jsonPath("$[0].style", is("accent")));
    }

    @Test
    void savesAValidBookingAsPending() throws Exception {
        String body = mvc.perform(viaCloudFront(post("/api/bookings"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andReturn().getResponse().getContentAsString();
        String id = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
        var row = jdbc.sql("select party_size, status, guest_email, notes, source from booking where id = ?::uuid")
                .param(id).query().singleRow();
        assertThat(row).containsEntry("party_size", 3).containsEntry("status", "PENDING")
                .containsEntry("guest_email", "sam@example.com").containsEntry("notes", "High chair please")
                .containsEntry("source", "WEB");
    }

    @Test
    void returnsFieldErrorsTheFormCanShow() throws Exception {
        mvc.perform(viaCloudFront(post("/api/bookings"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID.replace("19:00", "23:30").replace("sam@example.com", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.time", is("That time is no longer available. Please choose another.")))
                .andExpect(jsonPath("$.errors.email",
                        is("Please enter your email address, so we can confirm your table.")));
        mvc.perform(viaCloudFront(post("/api/bookings"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void dropsHoneypotRequestsWithoutSaving() throws Exception {
        Integer before = jdbc.sql("select count(*) from booking").query(Integer.class).single();
        mvc.perform(viaCloudFront(post("/api/bookings"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID.replace("\"website\":\"\"", "\"website\":\"http://spam\"")))
                .andExpect(status().isCreated());
        Integer after = jdbc.sql("select count(*) from booking").query(Integer.class).single();
        assertThat(after).isEqualTo(before);
    }

    @Test
    void refusesRequestsThatDidNotComeThroughCloudFront() throws Exception {
        mvc.perform(get("/api/public/menu")).andExpect(status().isForbidden());
        mvc.perform(get("/api/public/menu").header("X-Origin-Verify", "wrong")).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void limitsBookingRequestsPerVisitor() throws Exception {
        String ip = freshIp();
        for (int i = 0; i < 5; i++) {
            mvc.perform(viaCloudFront(post("/api/bookings"), ip)
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(viaCloudFront(post("/api/bookings"), ip)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").exists());
        // A different visitor is unaffected.
        mvc.perform(viaCloudFront(post("/api/bookings"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated());
    }
}
