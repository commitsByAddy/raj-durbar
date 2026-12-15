package uk.co.rajdurbar.api.staff;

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

    private final StaffPassword password;
    private final StaffSessions sessions;
    private final LoginThrottle throttle;
    private final AppProperties props;

    public StaffAuthController(StaffPassword password, StaffSessions sessions, LoginThrottle throttle,
            AppProperties props) {
        this.password = password;
        this.sessions = sessions;
        this.throttle = throttle;
        this.props = props;
    }

    /** 204 with the session cookie; 401 wrong password; 429 locked out. */
    @PostMapping(LOGIN)
    public ResponseEntity<Map<String, String>> login(@RequestBody LoginRequest body, HttpServletRequest request) {
        String ip = ClientIp.of(request, props.trustedProxyHops());
        if (!throttle.tryAttempt(ip)) {
            log.warn("Staff sign-in refused: too many attempts");
            long wait = props.staff().attemptWindow().toSeconds();
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(wait))
                    .body(Map.of("message", "Too many sign-in attempts. Please wait " + (wait / 60)
                            + " minutes and try again."));
        }
        if (!password.matches(body.password())) {
            log.warn("Staff sign-in failed: wrong password");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "That password isn't right."));
        }
        throttle.succeeded(ip);
        String token = sessions.create();
        log.info("Staff signed in");
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, StaffCookie.issue(token, sessions.idleTimeout()))
                .build();
    }

    /** Always 204; ends the session if there is one. */
    @PostMapping(LOGOUT)
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        sessions.delete(StaffCookie.read(request));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, StaffCookie.clear()).build();
    }

    /** 204 if signed in (the interceptor answers 401 otherwise). The staff screen checks this on load. */
    @GetMapping("/api/staff/session")
    public ResponseEntity<Void> session() {
        return ResponseEntity.noContent().build();
    }
}
