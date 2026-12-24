package uk.co.rajdurbar.api.staff;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * The two staff logins. One password box: the password tells which login it is.
 * The Admin password is {@link StaffPassword} (Secrets Manager). The Staff
 * password is a hash in the database, which the Admin sets on the staff screen.
 */
@Component
public class StaffLogins {

    private final StaffPassword admin;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final Argon2PasswordEncoder encoder = StaffPassword.encoder();

    public StaffLogins(StaffPassword admin, JdbcClient jdbc, Clock clock) {
        this.admin = admin;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * The login that {@code raw} opens, or empty. Both hashes are always
     * checked, so the time of the answer does not tell which password matched.
     */
    public Optional<StaffRole> roleFor(String raw) {
        boolean isAdmin = admin.matches(raw);
        boolean isStaff = staffMatches(raw);
        if (isAdmin) {
            return Optional.of(StaffRole.ADMIN);
        }
        return isStaff ? Optional.of(StaffRole.STAFF) : Optional.empty();
    }

    public boolean isAdminPassword(String raw) {
        return admin.matches(raw);
    }

    /** Identifies the current password of a login, so sessions from an old one stop working. "" if none. */
    String tag(StaffRole role) {
        if (role == StaffRole.ADMIN) {
            return admin.tag();
        }
        return staffHash().map(h -> StaffPassword.sha256Hex(h).substring(0, 16)).orElse("");
    }

    /** When the Admin last set the Staff password; empty if never (then only Admin can sign in). */
    public Optional<OffsetDateTime> staffChangedAt() {
        return jdbc.sql("select changed_at from staff_password where role = 'STAFF'")
                .query(OffsetDateTime.class).optional();
    }

    /** Stores a new Staff password as an Argon2id hash. Check it first with {@link StaffPasswordRules}. */
    public void setStaff(String raw) {
        jdbc.sql("""
                insert into staff_password (role, password_hash, changed_at) values ('STAFF', :hash, :now)
                on conflict (role) do update set password_hash = excluded.password_hash, changed_at = excluded.changed_at""")
                .param("hash", encoder.encode(raw))
                .param("now", OffsetDateTime.now(clock))
                .update();
    }

    private boolean staffMatches(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > StaffPassword.MAX_LENGTH) {
            return false;
        }
        return staffHash().map(h -> encoder.matches(raw, h)).orElse(false);
    }

    private Optional<String> staffHash() {
        return jdbc.sql("select password_hash from staff_password where role = 'STAFF'")
                .query(String.class).optional();
    }
}
