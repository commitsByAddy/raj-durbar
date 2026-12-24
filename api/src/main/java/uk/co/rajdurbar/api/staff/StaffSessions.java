package uk.co.rajdurbar.api.staff;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import uk.co.rajdurbar.api.config.AppProperties;

/**
 * Staff sessions in PostgreSQL, so they survive deploys and work across API
 * tasks. The cookie holds a random token; the table holds only its SHA-256.
 * Each request pushes the expiry out by the idle timeout (12 hours).
 */
@Component
public class StaffSessions {

    private static final Logger log = LoggerFactory.getLogger(StaffSessions.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;
    private final Clock clock;
    private final StaffLogins logins;
    private final Duration staffIdle;
    private final Duration adminIdle;

    public StaffSessions(JdbcClient jdbc, Clock clock, StaffLogins logins, AppProperties props) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.logins = logins;
        this.staffIdle = props.staff().idleTimeout();
        this.adminIdle = props.staff().adminIdleTimeout();
    }

    /** Staff: 12 hours, for the counter tablet. Admin: 1 hour, because it can change prices and hours. */
    public Duration idleTimeout(StaffRole role) {
        return role == StaffRole.ADMIN ? adminIdle : staffIdle;
    }

    /** Starts a session for {@code role} and returns the token for the cookie. */
    public String create(StaffRole role) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbc.sql("""
                insert into staff_session (id, role, password_tag, created_at, last_seen_at, expires_at)
                values (:id, :role, :tag, :now, :now, :expires)""")
                .param("id", StaffPassword.sha256Hex(token))
                .param("role", role.name())
                .param("tag", logins.tag(role))
                .param("now", now)
                .param("expires", now.plus(idleTimeout(role)))
                .update();
        return token;
    }

    /**
     * The role of the session, with its idle timer restarted, if the token is a
     * live session for the current password of that role. Otherwise empty.
     */
    public Optional<StaffRole> touch(String token) {
        if (token == null || token.isEmpty() || token.length() > 100) {
            return Optional.empty();
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        return jdbc.sql("""
                update staff_session
                   set last_seen_at = :now,
                       expires_at = case role when 'ADMIN' then :adminExpires else :staffExpires end
                 where id = :id and expires_at > :now
                   and ((role = 'ADMIN' and password_tag = :adminTag) or (role = 'STAFF' and password_tag = :staffTag))
                returning role""")
                .param("id", StaffPassword.sha256Hex(token))
                .param("adminTag", logins.tag(StaffRole.ADMIN))
                .param("staffTag", logins.tag(StaffRole.STAFF))
                .param("now", now)
                .param("adminExpires", now.plus(adminIdle))
                .param("staffExpires", now.plus(staffIdle))
                .query(String.class)
                .optional()
                .map(StaffRole::valueOf);
    }

    /** Ends every session of {@code role}, for example after its password changes. */
    public int deleteRole(StaffRole role) {
        return jdbc.sql("delete from staff_session where role = ?").param(role.name()).update();
    }

    public void delete(String token) {
        if (token != null && !token.isEmpty() && token.length() <= 100) {
            jdbc.sql("delete from staff_session where id = :id")
                    .param("id", StaffPassword.sha256Hex(token))
                    .update();
        }
    }

    /** Removes ended sessions, and any from an old password. */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
    void deleteEnded() {
        int removed = jdbc.sql("""
                delete from staff_session
                 where expires_at <= :now
                    or (role = 'ADMIN' and password_tag <> :adminTag)
                    or (role = 'STAFF' and password_tag <> :staffTag)""")
                .param("now", OffsetDateTime.now(clock))
                .param("adminTag", logins.tag(StaffRole.ADMIN))
                .param("staffTag", logins.tag(StaffRole.STAFF))
                .update();
        if (removed > 0) {
            log.info("Removed {} ended staff sessions", removed);
        }
    }
}
