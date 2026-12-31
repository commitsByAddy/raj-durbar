package uk.co.rajdurbar.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;

import uk.co.rajdurbar.api.booking.BookingRepository;
import uk.co.rajdurbar.api.booking.BookingStatus;
import uk.co.rajdurbar.api.booking.StaffBookingRules;
import uk.co.rajdurbar.api.email.EmailSender;
import uk.co.rajdurbar.api.email.OutboxSender;

/**
 * Whole app against a real PostgreSQL 17 (Testcontainers): migrations, seed
 * data, endpoints, the CloudFront secret check and the rate limit. Needs
 * Docker; runs in CI, and skips on machines without it.
 */
@SpringBootTest(properties = {
        "app.origin-verify-secret=test-secret",
        "app.booking-rate-limit.max-requests=5",
        // Tests send queued emails themselves (outboxSender.sendDue()), so the timer stays out of the way.
        "app.email.poll-interval=1h",
        // "correct horse battery staple"
        "app.staff.password-hash=$argon2id$v=19$m=19456,t=2,p=1$4xvObkP2Rq+8sDCpNSD+4A$aYzcAT54CCrLv9XVmF/m501GZXO2EdDSjYSyHzMRAUU",
        // No calls to Have I Been Pwned from tests.
        "app.staff.pwned-check=false",
})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiIntegrationTest.FixedClock.class, ApiIntegrationTest.RecordedEmails.class})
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

    /** Stands in for SES: records what was sent, and refuses addresses starting "bounce". */
    @TestConfiguration(proxyBeanMethods = false)
    static class RecordedEmails {
        record Sent(String to, String subject, String body, String html) {}

        static final java.util.List<Sent> SENT = new java.util.concurrent.CopyOnWriteArrayList<>();

        @Bean
        @Primary
        EmailSender recordingEmailSender() {
            return (to, subject, body, html) -> {
                if (to.startsWith("bounce")) {
                    throw new IllegalStateException("SES said no to " + to);
                }
                SENT.add(new Sent(to, subject, body, html));
            };
        }
    }

    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    BookingRepository bookings;

    @Autowired
    OutboxSender outboxSender;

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
                .andExpect(jsonPath("$.detail").exists());
    }

    /** RFC 9457 everywhere: controllers, Spring's own errors, filters and the sign-in check. */
    @Test
    void everyErrorIsAProblemDetail() throws Exception {
        String problem = "application/problem+json";
        mvc.perform(viaCloudFront(post("/api/bookings"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID.replace("19:00", "23:30")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(problem))
                .andExpect(jsonPath("$.type", is("https://rajdurbar.co.uk/problems/invalid-fields")))
                .andExpect(jsonPath("$.instance", is("/api/bookings")))
                .andExpect(jsonPath("$.errors.time").exists());
        // Straight to the load balancer, without CloudFront's secret.
        mvc.perform(get("/api/public/menu"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(problem))
                .andExpect(jsonPath("$.type", is("https://rajdurbar.co.uk/problems/forbidden")));
        mvc.perform(viaCloudFront(get("/api/staff/bookings"), freshIp()))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(problem))
                .andExpect(jsonPath("$.type", is("https://rajdurbar.co.uk/problems/sign-in-needed")));
        mvc.perform(viaCloudFront(get("/api/public/nothing-here"), freshIp()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(problem))
                .andExpect(jsonPath("$.message").doesNotExist());
        mvc.perform(viaCloudFront(delete("/api/bookings"), freshIp()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(problem))
                .andExpect(jsonPath("$.message").doesNotExist());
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
                .andExpect(jsonPath("$.detail").exists());
        // A different visitor is unaffected.
        mvc.perform(viaCloudFront(post("/api/bookings"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated());
    }

    // ---- Staff sign-in ----

    private static final String STAFF_COOKIE = "__Host-rd_staff";

    private static String password(String password) {
        return "{\"password\":\"" + password + "\"}";
    }

    /** Signs in from a fresh IP and returns the session token. */
    private String signIn() throws Exception {
        MockHttpServletResponse res = mvc.perform(viaCloudFront(post("/api/staff/login"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content(password("correct horse battery staple")))
                .andExpect(status().isNoContent())
                .andReturn().getResponse();
        return res.getCookie(STAFF_COOKIE).getValue();
    }

    private ResultActions checkSession(String token) throws Exception {
        return mvc.perform(viaCloudFront(get("/api/staff/session"), freshIp()).cookie(new Cookie(STAFF_COOKIE, token)));
    }

    @Test
    void signsStaffInWithASecureCookieAndOutAgain() throws Exception {
        String setCookie = mvc.perform(viaCloudFront(post("/api/staff/login"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content(password("correct horse battery staple")))
                .andExpect(status().isNoContent())
                .andReturn().getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).startsWith(STAFF_COOKIE + "=").contains("HttpOnly", "Secure", "SameSite=Strict",
                "Path=/", "Max-Age=3600");
        String token = setCookie.substring(STAFF_COOKIE.length() + 1, setCookie.indexOf(';'));

        // Only the token's hash is stored.
        assertThat(jdbc.sql("select count(*) from staff_session where id = ?").param(token)
                .query(Integer.class).single()).isZero();

        checkSession(token).andExpect(status().isOk()).andExpect(jsonPath("$.role", is("ADMIN")));
        mvc.perform(viaCloudFront(get("/api/staff/session"), freshIp()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").exists());

        mvc.perform(viaCloudFront(post("/api/staff/logout"), freshIp()).cookie(new Cookie(STAFF_COOKIE, token)))
                .andExpect(status().isNoContent());
        checkSession(token).andExpect(status().isUnauthorized());
    }

    @Test
    void refusesAWrongPassword() throws Exception {
        mvc.perform(viaCloudFront(post("/api/staff/login"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content(password("guess")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail", is("That password isn't right.")))
                .andExpect(result -> assertThat(result.getResponse().getHeader("Set-Cookie")).isNull());
    }

    @Test
    void protectsEveryStaffPath() throws Exception {
        for (String path : new String[] {"/api/staff", "/api/staff/session", "/api/staff/bookings",
                "/api/staff/session;x=1", "/api/staff/nothing-here"}) {
            mvc.perform(viaCloudFront(get(path), freshIp()))
                    .andExpect(status().isUnauthorized());
        }
        checkSession("made-up-token").andExpect(status().isUnauthorized());
    }

    @Test
    void endsASessionAfterTwelveIdleHours() throws Exception {
        String token = signIn();
        // As if the last request was 12 hours ago (the app's clock is fixed at 09:00 UTC).
        jdbc.sql("update staff_session set expires_at = timestamptz '2026-12-03 08:59:00+00'").update();
        checkSession(token)
                .andExpect(status().isUnauthorized())
                .andExpect(result -> assertThat(result.getResponse().getHeader("Set-Cookie")).contains("Max-Age=0"));
    }

    @Test
    void aNewPasswordSignsEveryDeviceOut() throws Exception {
        String token = signIn();
        jdbc.sql("update staff_session set password_tag = 'old-password'").update();
        checkSession(token).andExpect(status().isUnauthorized());
    }

    @Test
    void locksOutAVisitorAfterFiveAttempts() throws Exception {
        String ip = freshIp();
        for (int i = 0; i < 5; i++) {
            mvc.perform(viaCloudFront(post("/api/staff/login"), ip)
                            .contentType(MediaType.APPLICATION_JSON).content(password("guess " + i)))
                    .andExpect(status().isUnauthorized());
        }
        // Even the right password is refused while locked out.
        mvc.perform(viaCloudFront(post("/api/staff/login"), ip)
                        .contentType(MediaType.APPLICATION_JSON).content(password("correct horse battery staple")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").exists());
        signIn();  // another visitor is unaffected
    }

    // ---- Staff bookings ----

    private ResultActions staff(MockHttpServletRequestBuilder req, String token, String body) throws Exception {
        req = viaCloudFront(req, freshIp()).cookie(new Cookie(STAFF_COOKIE, token));
        if (body != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(req);
    }

    /** Saves an online request and returns its id. */
    private String onlineBooking(String date) throws Exception {
        String body = VALID.replace("2026-12-05", date);
        String json = mvc.perform(viaCloudFront(post("/api/bookings"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void staffAddAPhoneBookingAsConfirmed() throws Exception {
        String token = signIn();
        staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-10","time":"19:15","partySize":14,"name":"Office party",
                 "phone":"01932 000000","table":"10 + 11"}""")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.matchesPattern("/api/staff/bookings/[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.booking.status", is("CONFIRMED")))
                .andExpect(jsonPath("$.booking.source", is("STAFF")))
                .andExpect(jsonPath("$.booking.time", is("19:15")))
                .andExpect(jsonPath("$.booking.partySize", is(14)))
                .andExpect(jsonPath("$.booking.email", nullValue()))
                .andExpect(jsonPath("$.booking.table", is("10 + 11")));

        staff(get("/api/staff/bookings").param("date", "2026-12-10").param("status", "CONFIRMED"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookings[?(@.name == 'Office party')]", hasSize(1)));

        staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-10","time":"19:15","partySize":51,"name":"","phone":"01932 000000"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.partySize").exists())
                .andExpect(jsonPath("$.errors.name").exists());
    }

    @Test
    void staffBookingWithAnEmailSendsTheConfirmation() throws Exception {
        String token = signIn();
        staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-18","time":"19:00","partySize":4,"name":"Lee Chan",
                 "phone":"07700 900555","email":"lee@example.com"}""")
                .andExpect(status().isCreated());
        // The same day, by phone and with no email: nothing to send.
        staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-18","time":"20:00","partySize":2,"name":"No Email","phone":"07700 900556"}""")
                .andExpect(status().isCreated());

        outboxSender.sendDue();

        assertThat(sentAbout("Friday 18 December")).containsExactly("Your table is booked: Friday 18 December, 7pm");
        assertThat(RecordedEmails.SENT).anyMatch(e -> e.to().equals("lee@example.com")
                && e.body().contains("A table for 4") && e.html() != null);
    }

    @Test
    void staffAddingAnEmailToAPhoneBookingSendsTheConfirmation() throws Exception {
        String token = signIn();
        // A phone booking with no email, then staff add the address.
        String json = staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-19","time":"18:00","partySize":3,"name":"Ravi Shah","phone":"07700 900558"}""")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = json.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
        staff(patch("/api/staff/bookings/" + id), token, """
                {"email":"ravi@example.com"}""")
                .andExpect(status().isOk());

        outboxSender.sendDue();

        assertThat(sentAbout("Saturday 19 December")).containsExactly("Your table is booked: Saturday 19 December, 6pm");
    }

    @Test
    void staffConfirmEditAndCancelAnOnlineRequest() throws Exception {
        String token = signIn();
        String id = onlineBooking("2026-12-11");

        staff(get("/api/staff/bookings").param("date", "2026-12-11").param("status", "PENDING"), token, null)
                .andExpect(jsonPath("$.bookings[?(@.id == '" + id + "')]", hasSize(1)));

        // Accepting a request is its own action (it will email the guest), not a PATCH.
        staff(patch("/api/staff/bookings/" + id), token, "{\"status\":\"CONFIRMED\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());
        staff(post("/api/staff/bookings/" + id + ":confirm"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status", is("CONFIRMED")))
                .andExpect(jsonPath("$.booking.notes", is("High chair please")));
        // A retry from a flaky tablet is harmless.
        staff(post("/api/staff/bookings/" + id + ":confirm"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status", is("CONFIRMED")));
        // Too late to decline once confirmed.
        staff(post("/api/staff/bookings/" + id + ":decline"), token, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());

        // Missing fields stay as they are; "" clears an optional one.
        staff(patch("/api/staff/bookings/" + id), token, "{\"partySize\":4,\"table\":\"7\",\"notes\":\"\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.partySize", is(4)))
                .andExpect(jsonPath("$.booking.table", is("7")))
                .andExpect(jsonPath("$.booking.notes", nullValue()))
                .andExpect(jsonPath("$.booking.name", is("Sam Patel")));

        staff(patch("/api/staff/bookings/" + id), token, "{\"status\":\"PENDING\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());

        staff(patch("/api/staff/bookings/" + id), token, "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status", is("CANCELLED")));

        // Cancelled is final: no edits.
        staff(patch("/api/staff/bookings/" + id), token, "{\"notes\":\"late\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());
    }

    @Test
    void staffDeclineARequest() throws Exception {
        String token = signIn();
        String id = onlineBooking("2026-12-13");
        staff(post("/api/staff/bookings/" + id + ":decline"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status", is("DECLINED")));
        staff(post("/api/staff/bookings/" + id + ":confirm"), token, null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void refusesAChangeAnotherDeviceBeatItTo() throws Exception {
        String token = signIn();
        String id = onlineBooking("2026-12-12");
        // Read as PENDING here, declined elsewhere before this save lands.
        BookingRepository.Row stored = bookings.find(java.util.UUID.fromString(id)).orElseThrow();
        jdbc.sql("update booking set status = 'DECLINED' where id = ?::uuid").param(id).update();
        StaffBookingRules.Valid same = new StaffBookingRules.Valid(stored.bookingDate(), stored.bookingTime(),
                stored.partySize(), stored.guestName(), stored.guestEmail(), stored.guestPhone(), stored.notes(),
                stored.tableLabel());
        assertThat(bookings.update(stored.id(), BookingStatus.PENDING, same, BookingStatus.CONFIRMED)).isFalse();

        staff(post("/api/staff/bookings/" + id + ":confirm"), token, null)
                .andExpect(status().isBadRequest());
        staff(post("/api/staff/bookings/00000000-0000-0000-0000-000000000000:confirm"), token, null)
                .andExpect(status().isNotFound());
        staff(post("/api/staff/bookings/not-a-uuid:confirm"), token, null)
                .andExpect(status().isNotFound());
    }

    @Test
    void listsFromTodayByDefaultAndRejectsBadFilters() throws Exception {
        String token = signIn();
        jdbc.sql("""
                insert into booking (booking_date, booking_time, party_size, guest_name, guest_phone, status, source)
                values ('2026-12-01', '19:00', 2, 'Past guest', '07700 900123', 'CONFIRMED', 'STAFF')""").update();
        staff(get("/api/staff/bookings"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookings[?(@.name == 'Past guest')]", hasSize(0)));
        staff(get("/api/staff/bookings").param("status", "confirmed"), token, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());
        staff(get("/api/staff/bookings").param("date", "tomorrow"), token, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.date").exists());
    }

    // ---- Guest emails ----

    private java.util.List<String> queued(String bookingId) {
        return jdbc.sql("select kind from email_outbox where booking_id = ?::uuid order by created_at")
                .param(bookingId).query(String.class).list();
    }

    private static java.util.List<String> sentAbout(String date) {
        return RecordedEmails.SENT.stream().filter(e -> e.subject().contains(date) || e.body().contains(date))
                .map(RecordedEmails.Sent::subject).toList();
    }

    @Test
    void emailsTheGuestAtEachStep() throws Exception {
        String token = signIn();
        String id = onlineBooking("2026-12-14");
        assertThat(queued(id)).containsExactly("REQUEST_RECEIVED");

        staff(post("/api/staff/bookings/" + id + ":confirm"), token, "{\"message\":\"Window table for you.\"}")
                .andExpect(status().isOk());
        // A retry from the tablet doesn't email twice.
        staff(post("/api/staff/bookings/" + id + ":confirm"), token, null).andExpect(status().isOk());
        // Notes and table don't concern the guest; a new party size does.
        staff(patch("/api/staff/bookings/" + id), token, "{\"table\":\"4\"}").andExpect(status().isOk());
        staff(patch("/api/staff/bookings/" + id), token, "{\"partySize\":5}").andExpect(status().isOk());
        assertThat(queued(id)).containsExactly("REQUEST_RECEIVED", "CONFIRMED", "CHANGED");

        outboxSender.sendDue();

        assertThat(queued(id)).isEmpty();  // sent emails aren't kept
        assertThat(sentAbout("Monday 14 December")).containsExactly(
                "We've got your booking request",
                "Your table is booked: Monday 14 December, 7pm",
                "Your booking has changed: Monday 14 December, 7pm");
        assertThat(RecordedEmails.SENT).anyMatch(e -> e.to().equals("sam@example.com")
                && e.subject().equals("Your table is booked: Monday 14 December, 7pm")
                && e.body().contains("A table for 3") && e.body().contains("Window table for you.")
                // The HTML part comes through the outbox too.
                && e.html() != null && e.html().contains("Window table for you."));
    }

    @Test
    void emailsADeclineAndNothingForCancellations() throws Exception {
        String token = signIn();
        String declined = onlineBooking("2026-12-15");
        staff(post("/api/staff/bookings/" + declined + ":decline"), token, null).andExpect(status().isOk());
        assertThat(queued(declined)).containsExactly("REQUEST_RECEIVED", "DECLINED");

        String cancelled = onlineBooking("2026-12-16");
        staff(post("/api/staff/bookings/" + cancelled + ":confirm"), token, null).andExpect(status().isOk());
        staff(patch("/api/staff/bookings/" + cancelled), token, "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isOk());
        assertThat(queued(cancelled)).containsExactly("REQUEST_RECEIVED", "CONFIRMED");
    }

    @Test
    void phoneBookingsWithoutEmailQueueNothing() throws Exception {
        String token = signIn();
        String json = staff(post("/api/staff/bookings"), token, """
                {"date":"2026-12-17","time":"19:00","partySize":2,"name":"Walk-in","phone":"01932 000000"}""")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = json.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
        staff(patch("/api/staff/bookings/" + id), token, "{\"time\":\"20:00\"}").andExpect(status().isOk());
        assertThat(queued(id)).isEmpty();
    }

    @Test
    void retriesAnEmailThatFailedLater() throws Exception {
        String body = VALID.replace("2026-12-05", "2026-12-18").replace("sam@example.com", "bounce@example.com");
        String json = mvc.perform(viaCloudFront(post("/api/bookings"), freshIp())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = json.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        outboxSender.sendDue();
        outboxSender.sendDue();  // not due again yet, so not tried a second time

        var row = jdbc.sql("""
                select attempts, last_error, send_after > now() as later, failed_at is null as retrying
                  from email_outbox where booking_id = ?::uuid""")
                .param(id).query().singleRow();
        assertThat(row).containsEntry("attempts", 1)
                .containsEntry("last_error", "IllegalStateException")
                .containsEntry("later", true)
                .containsEntry("retrying", true);
    }
}
