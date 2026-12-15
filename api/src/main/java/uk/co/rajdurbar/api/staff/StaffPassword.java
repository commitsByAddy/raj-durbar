package uk.co.rajdurbar.api.staff;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

import uk.co.rajdurbar.api.config.AppProperties;

/**
 * The one shared staff password (requirements.md 2.4), stored only as an
 * Argon2id hash. Fails closed: outside the {@code local} profile the app
 * won't start without a valid hash.
 */
@Component
public class StaffPassword {

    private static final Logger log = LoggerFactory.getLogger(StaffPassword.class);

    /** Longer input is refused before hashing, so huge bodies can't tie up the CPU. */
    static final int MAX_LENGTH = 256;

    /** Argon2id, OWASP's minimum: 19 MiB memory, 2 iterations, 1 lane; 16-byte salt, 32-byte hash. */
    static Argon2PasswordEncoder encoder() {
        return new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
    }

    private final Argon2PasswordEncoder encoder = encoder();
    private final String hash;
    private final String tag;

    public StaffPassword(AppProperties props, Environment env) {
        this.hash = props.staff().passwordHash().strip();
        if (hash.isEmpty()) {
            if (!env.matchesProfiles("local")) {
                throw new IllegalStateException("app.staff.password-hash (STAFF_PASSWORD_HASH) is not set. "
                        + "Only the 'local' profile may run without it.");
            }
            log.warn("No staff password hash set: staff sign-in is disabled");
        } else if (!hash.startsWith("$argon2id$")) {
            throw new IllegalStateException("app.staff.password-hash (STAFF_PASSWORD_HASH) must be the Argon2id hash "
                    + "printed by ./gradlew hashStaffPassword, not the password itself.");
        }
        this.tag = hash.isEmpty() ? "" : sha256Hex(hash).substring(0, 16);
    }

    /** Whether {@code raw} is the staff password. Always false when sign-in is disabled. */
    public boolean matches(String raw) {
        if (hash.isEmpty() || raw == null || raw.isEmpty() || raw.length() > MAX_LENGTH) {
            return false;
        }
        return encoder.matches(raw, hash);
    }

    /** Identifies the current password, so sessions from an old one stop working. */
    String tag() {
        return tag;
    }

    static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);  // every JVM has SHA-256
        }
    }
}
