package uk.co.rajdurbar.api.staff;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Prints the Argon2id hash of a new shared staff password, to store as
 * STAFF_PASSWORD_HASH. Run: {@code ./gradlew -q --console=plain hashStaffPassword}.
 * The password itself is never stored anywhere.
 */
public final class HashStaffPassword {

    static final int MIN_LENGTH = 12;

    private HashStaffPassword() {}

    public static void main(String[] args) throws IOException {
        String password;
        Console console = System.console();
        if (console != null) {
            char[] first = console.readPassword("New staff password: ");
            char[] again = console.readPassword("Same again: ");
            if (first == null || !Arrays.equals(first, again)) {
                fail("The two passwords don't match.");
            }
            password = new String(first);
        } else {
            // Under Gradle there's no console, so the typing shows. Clear the screen afterwards.
            System.err.print("New staff password (it will show as you type): ");
            password = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).readLine();
        }
        String problem = check(password);
        if (problem != null) {
            fail(problem);
        }
        System.out.println(StaffPassword.encoder().encode(password));
    }

    /** Null if the password is acceptable, otherwise why not. */
    static String check(String password) {
        if (password == null || password.strip().length() < MIN_LENGTH) {
            return "Use at least " + MIN_LENGTH + " characters, e.g. three or four random words.";
        }
        if (password.length() > StaffPassword.MAX_LENGTH) {
            return "Use at most " + StaffPassword.MAX_LENGTH + " characters.";
        }
        if (!password.equals(password.strip())) {
            return "Don't start or end with a space: it's easy to lose when typing on the tablet.";
        }
        return null;
    }

    private static void fail(String message) {
        System.err.println(message);
        System.exit(1);
    }
}
