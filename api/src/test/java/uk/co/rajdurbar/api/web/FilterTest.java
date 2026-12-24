package uk.co.rajdurbar.api.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import uk.co.rajdurbar.api.config.AppProperties;
import uk.co.rajdurbar.api.email.EmailConfigTest;

/** The filters see the same path Spring routes on, so odd spellings can't slip past them. */
class FilterTest {

    @RestController
    static class Stub {
        @PostMapping("/api/bookings")
        ResponseEntity<String> book() {
            return ResponseEntity.status(201).body("created");
        }

        @GetMapping("/api/public/menu")
        String menu() {
            return "menu";
        }
    }

    private static AppProperties props(String secret, int maxBookings) {
        return new AppProperties(secret, 2, ZoneId.of("Europe/London"),
                new AppProperties.RateLimit(maxBookings, Duration.ofMinutes(10)),
                new AppProperties.Staff("", Duration.ofHours(12), Duration.ofHours(1), false, 5, 100, Duration.ofMinutes(15)),
                EmailConfigTest.EMAIL);
    }

    private static int status(MockMvc mvc, org.springframework.test.web.servlet.RequestBuilder req) throws Exception {
        return mvc.perform(req).andReturn().getResponse().getStatus();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/bookings", "/api/bookings;x=1", "/api/bookings;jsessionid=abc"})
    void rateLimitCoversEverySpellingOfTheBookingPath(String path) throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new Stub())
                .addFilters(new BookingRateLimitFilter(props("", 2), Clock.systemUTC()))
                .build();
        assertThat(status(mvc, post(path))).isEqualTo(201);
        assertThat(status(mvc, post(path))).isEqualTo(201);
        assertThat(status(mvc, post(path))).isEqualTo(429);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/public/menu", "/api;x=1/public/menu", "/api/public/menu;x=1"})
    void originCheckCoversEverySpellingOfApiPaths(String path) throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new Stub())
                .addFilters(new OriginVerifyFilter(props("s3cret", 5), new MockEnvironment()))
                .build();
        assertThat(status(mvc, get(path))).isEqualTo(403);
        assertThat(status(mvc, get(path).header("X-Origin-Verify", "s3cret"))).isEqualTo(200);
    }

    @Test
    void refusesToStartWithoutTheSecretUnlessLocal() {
        assertThatThrownBy(() -> new OriginVerifyFilter(props("", 5), new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ORIGIN_VERIFY_SECRET");
        MockEnvironment local = new MockEnvironment();
        local.setActiveProfiles("local");
        new OriginVerifyFilter(props("", 5), local); // allowed
    }
}
