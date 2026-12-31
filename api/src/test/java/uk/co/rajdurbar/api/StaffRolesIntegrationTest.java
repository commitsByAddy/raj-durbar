package uk.co.rajdurbar.api;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;

/**
 * The two staff logins (requirements.md 2.4) against a real PostgreSQL: one
 * password box, Admin and Staff roles, Admin-only endpoints, the Staff password
 * that the Admin sets, and the history of which login made a change.
 */
@SpringBootTest(properties = {
        "app.origin-verify-secret=test-secret",
        "app.email.poll-interval=1h",
        // The Admin password: "correct horse battery staple"
        "app.staff.password-hash=$argon2id$v=19$m=19456,t=2,p=1$4xvObkP2Rq+8sDCpNSD+4A$aYzcAT54CCrLv9XVmF/m501GZXO2EdDSjYSyHzMRAUU",
        // No calls to Have I Been Pwned from tests.
        "app.staff.pwned-check=false",
})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ContentAdminIntegrationTest.FixedClock.class})
@EnabledIf("dockerAvailable")
class StaffRolesIntegrationTest {

    static boolean dockerAvailable() {
        return DockerClientFactory.instance().isDockerAvailable();
    }

    private static final String COOKIE = "__Host-rd_staff";
    private static final String ADMIN_PASSWORD = "correct horse battery staple";
    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    @Autowired
    MockMvc mvc;

    private static MockHttpServletRequestBuilder viaCloudFront(MockHttpServletRequestBuilder req) {
        return req.header("X-Origin-Verify", "test-secret")
                .header("X-Forwarded-For", "192.0.2." + NEXT_IP.getAndIncrement() + ", 130.176.0.1");
    }

    private ResultActions signIn(String password) throws Exception {
        return mvc.perform(viaCloudFront(post("/api/staff/login"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"" + password + "\"}"));
    }

    private String token(String password) throws Exception {
        return signIn(password).andExpect(status().isNoContent()).andReturn().getResponse().getCookie(COOKIE).getValue();
    }

    private ResultActions as(String token, MockHttpServletRequestBuilder req, String body) throws Exception {
        req = viaCloudFront(req).cookie(new Cookie(COOKIE, token));
        if (body != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(req);
    }

    @Test
    void adminSetsTheStaffPasswordAndStaffSeeBookingsOnly() throws Exception {
        String admin = token(ADMIN_PASSWORD);
        as(admin, get("/api/staff/session"), null).andExpect(jsonPath("$.role", is("ADMIN")));
        // A session Admin cookie lasts 1 hour, not 12.
        String cookie = signIn(ADMIN_PASSWORD).andReturn().getResponse().getHeader("Set-Cookie");
        org.assertj.core.api.Assertions.assertThat(cookie).contains("Max-Age=3600");

        // Until the Admin sets it, no Staff password works.
        as(admin, get("/api/staff/staff-password"), null).andExpect(jsonPath("$.set", is(false)));
        signIn("tablet password for staff").andExpect(status().isUnauthorized());

        // The rules: long enough, and not the Admin password.
        as(admin, put("/api/staff/staff-password"), "{\"password\":\"short\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists());
        as(admin, put("/api/staff/staff-password"), "{\"password\":\"" + ADMIN_PASSWORD + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password", is("Use a password that is different from yours.")));
        as(admin, put("/api/staff/staff-password"), "{\"password\":\"tablet password for staff\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.set", is(true)));

        // Staff sign in through the same box, and get bookings only.
        String staff = token("tablet password for staff");
        as(staff, get("/api/staff/session"), null).andExpect(jsonPath("$.role", is("STAFF")));
        as(staff, get("/api/staff/bookings"), null).andExpect(status().isOk());
        for (String path : new String[] {"/api/staff/menu-sections", "/api/staff/opening-hours",
                "/api/staff/special-hours", "/api/staff/offers", "/api/staff/staff-password", "/api/staff/activity"}) {
            // 404, not 403: nothing tells Staff that an Admin area exists.
            as(staff, get(path), null).andExpect(status().isNotFound());
        }
        as(staff, put("/api/staff/staff-password"), "{\"password\":\"staff take over admin\"}")
                .andExpect(status().isNotFound());
        as(staff, post("/api/staff/menu-items:reorder"), "{}").andExpect(status().isNotFound());

        // A booking that Staff add: Staff see what changed but not which login
        // (so they never see the word Admin); the Admin sees "by Staff".
        as(staff, post("/api/staff/bookings"), """
                {"date":"2026-12-12","time":"19:00","partySize":2,"name":"Phone Guest","phone":"07700 900300"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.lastChange.by").doesNotExist())
                .andExpect(jsonPath("$.booking.lastChange.action", is("ADDED")));
        as(admin, get("/api/staff/bookings").param("date", "2026-12-12"), null)
                .andExpect(jsonPath("$.bookings[0].lastChange.by", is("Staff")));
        as(admin, get("/api/staff/activity"), null)
                .andExpect(jsonPath("$.activity[*].summary", hasItem("Staff password changed")))
                .andExpect(jsonPath("$.activity[0].by", is("Staff")));

        // A new Staff password signs Staff out, and only Staff.
        as(admin, put("/api/staff/staff-password"), "{\"password\":\"a new tablet password\"}").andExpect(status().isOk());
        as(staff, get("/api/staff/session"), null).andExpect(status().isUnauthorized());
        as(admin, get("/api/staff/session"), null).andExpect(status().isOk());
        signIn("tablet password for staff").andExpect(status().isUnauthorized());
        signIn("a new tablet password").andExpect(status().isNoContent());
    }

    @Test
    void aWrongPasswordGetsTheSameAnswerForBothLogins() throws Exception {
        signIn("not a password at all").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail", is("That password isn't right.")));
    }
}
