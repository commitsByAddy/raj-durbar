package uk.co.rajdurbar.api.staff;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import uk.co.rajdurbar.api.web.Problems;

/**
 * Admin only (StaffWebConfig.ADMIN_PATHS): the Staff password and the history
 * of changes. The Admin password is not here: it changes only with the script
 * (api/scripts/set-staff-password.sh), so no screen can change it.
 */
@RestController
public class StaffPasswordController {

    private static final Logger log = LoggerFactory.getLogger(StaffPasswordController.class);
    static final int MIN_LENGTH = 12;

    private final StaffLogins logins;
    private final StaffSessions sessions;
    private final PwnedPasswords pwned;
    private final StaffActivity activity;

    public StaffPasswordController(StaffLogins logins, StaffSessions sessions, PwnedPasswords pwned,
            StaffActivity activity) {
        this.logins = logins;
        this.sessions = sessions;
        this.pwned = pwned;
        this.activity = activity;
    }

    public record PasswordRequest(String password) {}

    /** {@code set}: false until the Admin sets it; then only the Admin login works. */
    public record PasswordState(boolean set, OffsetDateTime changedAt) {}

    @GetMapping("/api/staff/staff-password")
    public PasswordState state() {
        return logins.staffChangedAt().map(t -> new PasswordState(true, t)).orElse(new PasswordState(false, null));
    }

    /**
     * Sets the Staff password, and signs out every Staff session. 200 with the
     * new state; 400 {@code errors.password} if the password is too short, is the
     * Admin password, or is in a list of leaked passwords.
     */
    @PutMapping("/api/staff/staff-password")
    public ResponseEntity<?> set(@RequestBody PasswordRequest body) {
        String password = body == null ? null : body.password();
        String problem = check(password);
        if (problem != null) {
            return Problems.fields(Map.of("password", problem));
        }
        logins.setStaff(password);
        int ended = sessions.deleteRole(StaffRole.STAFF);
        activity.record("STAFF_PASSWORD", null, "Staff password changed");
        log.info("Staff password changed; {} Staff sessions ended", ended);
        return ResponseEntity.ok(state());
    }

    private String check(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            return "Use at least " + MIN_LENGTH + " characters, for example three or four random words.";
        }
        if (password.length() > StaffPassword.MAX_LENGTH) {
            return "Use at most " + StaffPassword.MAX_LENGTH + " characters.";
        }
        if (!password.equals(password.strip())) {
            return "Don't start or end with a space: it is easy to lose when you type on the tablet.";
        }
        if (logins.isAdminPassword(password)) {
            return "Use a password that is different from yours.";
        }
        if (pwned.isLeaked(password).orElse(false)) {
            return "This password is in a list of leaked passwords. Please choose another one.";
        }
        return null;
    }

    public record Activity(OffsetDateTime at, String by, String action, String bookingId, String summary) {

        static Activity of(StaffActivity.Entry e) {
            return new Activity(e.at(), StaffRole.valueOf(e.role()).label(), e.action(),
                    e.bookingId() == null ? null : e.bookingId().toString(), e.summary());
        }
    }

    /** The newest changes first (at most 200). 200 {@code {"activity": [...]}}. */
    @GetMapping("/api/staff/activity")
    public Map<String, List<Activity>> activity(@RequestParam(defaultValue = "100") int limit) {
        return Map.of("activity", activity.recent(limit).stream().map(Activity::of).toList());
    }
}
