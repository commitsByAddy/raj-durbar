package uk.co.rajdurbar.api.staff;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PwnedPasswordsTest {

    @Test
    void sendsOnlyTheFirstFiveCharactersOfTheHash() {
        // SHA-1 of "password", a well-known leaked password.
        assertThat(PwnedPasswords.sha1Hex("password")).isEqualTo("5BAA61E4C9B93F3F0682250B6CF8331B7EE68FD8");
    }

    @Test
    void findsTheSuffixAndIgnoresPaddingLines() {
        String body = "003D68EB55068C33ACE09247EE4C639306B:3\r\n1E4C9B93F3F0682250B6CF8331B7EE68FD8:9545824\r\n"
                + "FFFF0000000000000000000000000000000:0\r\n";
        assertThat(PwnedPasswords.inRange(body, "1E4C9B93F3F0682250B6CF8331B7EE68FD8")).isTrue();
        assertThat(PwnedPasswords.inRange(body, "FFFF0000000000000000000000000000000")).isFalse();
        assertThat(PwnedPasswords.inRange(body, "0000000000000000000000000000000000A")).isFalse();
    }
}
