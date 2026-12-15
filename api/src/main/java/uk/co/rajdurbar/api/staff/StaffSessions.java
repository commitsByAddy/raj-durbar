package uk.co.rajdurbar.api.staff;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;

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
    private final StaffPassword password;
    private final Duration idleTimeout;

    public StaffSessions(JdbcClient jdbc, Clock clock, StaffPassword password, AppProperties props) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.password = password;
        this.idleTimeout = props.staff().idleTimeout();
    }

    public Duration idleTimeout() {
        return idleTimeout;
    }

    /** Starts a session and returns the token for the cookie. */
    public String create() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbc.sql("""
                insert into staff_session (id, password_tag, created_at, last_seen_at, expires_at)
                values (:id, :tag, :now, :now, :expires)""")
                .param("id", StaffPassword.sha256Hex(token))
                .param("tag", password.tag())
                .param("now", now)
                .param("expires", now.plus(idleTimeout))
                .update();
        return token;
    }

    /** True, and the idle timer restarted, if the token is a live session for the current password. */
    public boolean touch(String token) {
        if (token == null || token.isEmpty() || token.length() > 100) {
            return false;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        return jdbc.sql("""
                update staff_session set last_seen_at = :now, expires_at = :expires
                where id = :id and password_tag = :tag and expires_at > :now""")
                .param("id", StaffPassword.sha256Hex(token))
                .param("tag", password.tag())
                .param("now", now)
                .param("expires", now.plus(idleTimeout))
                .update() == 1;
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
        int removed = jdbc.sql("delete from staff_session where expires_at <= :now or password_tag <> :tag")
                .param("now", OffsetDateTime.now(clock))
                .param("tag", password.tag())
                .update();
        if (removed > 0) {
            log.info("Removed {} ended staff sessions", removed);
        }
    }
}
