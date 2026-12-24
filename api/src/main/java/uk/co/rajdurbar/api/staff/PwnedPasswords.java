package uk.co.rajdurbar.api.staff;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import uk.co.rajdurbar.api.config.AppProperties;

/**
 * Checks a new password against the leaked passwords of Have I Been Pwned, with
 * the range API: only the first 5 characters of the SHA-1 hash leave the server,
 * never the password. If the service does not answer, the check is skipped:
 * it must not stop the Admin from changing the Staff password.
 */
@Component
public class PwnedPasswords {

    private static final Logger log = LoggerFactory.getLogger(PwnedPasswords.class);
    private static final URI RANGE = URI.create("https://api.pwnedpasswords.com/range/");

    private final boolean enabled;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public PwnedPasswords(AppProperties props) {
        this.enabled = props.staff().pwnedCheck();
    }

    /** True if leaked, false if not, empty if unknown (check off, or no answer). */
    public Optional<Boolean> isLeaked(String password) {
        if (!enabled) {
            return Optional.empty();
        }
        String sha1 = sha1Hex(password);
        try {
            HttpResponse<String> res = http.send(HttpRequest.newBuilder(RANGE.resolve(sha1.substring(0, 5)))
                            .timeout(Duration.ofSeconds(3))
                            .header("Add-Padding", "true")
                            .header("User-Agent", "raj-durbar-api")
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                log.warn("Have I Been Pwned answered {}: check skipped", res.statusCode());
                return Optional.empty();
            }
            return Optional.of(inRange(res.body(), sha1.substring(5)));
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Have I Been Pwned did not answer ({}): check skipped", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /**
     * Whether the range answer lists {@code suffix} with a count above 0.
     * Lines are "SUFFIX:COUNT"; padding lines have count 0.
     */
    static boolean inRange(String body, String suffix) {
        for (String line : body.split("\r?\n")) {
            int colon = line.indexOf(':');
            if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase(suffix)) {
                return !line.substring(colon + 1).trim().equals("0");
            }
        }
        return false;
    }

    static String sha1Hex(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d).toUpperCase(Locale.ROOT);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
