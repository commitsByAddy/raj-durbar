package uk.co.rajdurbar.api.staff;

import java.util.Optional;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import uk.co.rajdurbar.api.config.AppProperties;
import uk.co.rajdurbar.api.web.ClientIp;
import uk.co.rajdurbar.api.web.Problems;

/**
 * Staff sign-in with the one shared password (requirements.md 2.4).
 * Log lines never include the IP or anything typed.
 */
@RestController
public class StaffAuthController {

    static final String LOGIN = "/api/staff/login";
    static final String LOGOUT = "/api/staff/logout";

    private static final Logger log = LoggerFactory.getLogger(StaffAuthController.class);

    public record LoginRequest(String password) {}

    private final StaffLogins logins;
    private final StaffSessions sessions;
    private final LoginThrottle throttle;
    private final AppProperties props;

    public StaffAuthController(StaffLogins logins, StaffSessions sessions, LoginThrottle throttle,
            AppProperties props) {
        this.logins = logins;
        this.sessions = sessions;
        this.throttle = throttle;
        this.props = props;
    }

    /** 204 with the session cookie; 401 wrong password; 429 locked out (problem details). */
    @PostMapping(LOGIN)
    public ResponseEntity<?> login(@RequestBody LoginRequest body, HttpServletRequest request) {
        String ip = ClientIp.of(request, props.trustedProxyHops());
        if (!throttle.tryAttempt(ip)) {
            log.warn("Staff sign-in refused: too many attempts");
            long wait = props.staff().attemptWindow().toSeconds();
            return Problems.tooManyRequests(wait, "Too many sign-in attempts. Please wait " + (wait / 60)
                    + " minutes and try again.");
        }
        // One password box for both logins. The same answer for any wrong
        // password, so it does not show that two logins exist.
        Optional<StaffRole> role = logins.roleFor(body.password());
        if (role.isEmpty()) {
            log.warn("Staff sign-in failed: wrong password");
            return Problems.wrongPassword("That password isn't right.");
        }
        throttle.succeeded(ip);
        String token = sessions.create(role.get());
        log.info("Staff signed in: {}", role.get());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, StaffCookie.issue(token, sessions.idleTimeout(role.get())))
                .build();
    }

    /** Always 204; ends the session if there is one. */
    @PostMapping(LOGOUT)
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        sessions.delete(StaffCookie.read(request));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, StaffCookie.clear()).build();
    }

    /** The login of this session (the interceptor answers 401 when signed out). The staff screen checks this on load. */
    public record Session(StaffRole role) {}

    /** 200 {@code {"role": "ADMIN" | "STAFF"}}. */
    @GetMapping("/api/staff/session")
    public Session session() {
        return new Session(StaffRole.current());
    }
}
