package uk.co.rajdurbar.api.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import uk.co.rajdurbar.api.config.AppProperties;
import uk.co.rajdurbar.api.email.EmailConfigTest;

class StaffPasswordTest {

    /** Hash of "correct horse battery staple", from ./gradlew hashStaffPassword. */
    static final String HASH =
            "$argon2id$v=19$m=19456,t=2,p=1$4xvObkP2Rq+8sDCpNSD+4A$aYzcAT54CCrLv9XVmF/m501GZXO2EdDSjYSyHzMRAUU";

    static AppProperties props(String hash, int perVisitor, int overall) {
        return new AppProperties("", 2, ZoneId.of("Europe/London"),
                new AppProperties.RateLimit(5, Duration.ofMinutes(10)),
                new AppProperties.Staff(hash, Duration.ofHours(12), Duration.ofHours(1), false, perVisitor, overall, Duration.ofMinutes(15)),
                EmailConfigTest.EMAIL);
    }

    private static MockEnvironment local() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("local");
        return env;
    }

    @Test
    void checksThePasswordAgainstTheHash() {
        StaffPassword password = new StaffPassword(props(HASH, 5, 100), new MockEnvironment());
        assertThat(password.matches("correct horse battery staple")).isTrue();
        assertThat(password.matches("correct horse battery stapl")).isFalse();
        assertThat(password.matches("")).isFalse();
        assertThat(password.matches(null)).isFalse();
        assertThat(password.matches("x".repeat(StaffPassword.MAX_LENGTH + 1))).isFalse();
    }

    @Test
    void refusesToStartWithoutAHashUnlessLocal() {
        assertThatThrownBy(() -> new StaffPassword(props("", 5, 100), new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("STAFF_PASSWORD_HASH");
        StaffPassword disabled = new StaffPassword(props("", 5, 100), local());
        assertThat(disabled.matches("anything")).isFalse();
        assertThat(disabled.matches("")).isFalse();
    }

    @Test
    void refusesAPlainPasswordInPlaceOfTheHash() {
        assertThatThrownBy(() -> new StaffPassword(props("correct horse battery staple", 5, 100), local()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("hashStaffPassword");
    }

    @Test
    void aNewPasswordGetsANewTag() {
        String other = StaffPassword.encoder().encode("another long password");
        assertThat(new StaffPassword(props(HASH, 5, 100), local()).tag())
                .isNotEqualTo(new StaffPassword(props(other, 5, 100), local()).tag())
                .hasSize(16);
    }

    @Test
    void hashToolRefusesWeakPasswords() {
        assertThat(HashStaffPassword.check("short")).contains("at least");
        assertThat(HashStaffPassword.check(null)).contains("at least");
        assertThat(HashStaffPassword.check(" correct horse battery")).contains("space");
        assertThat(HashStaffPassword.check("correct horse battery staple")).isNull();
    }

    @Test
    void locksOutAVisitorAfterTooManyAttempts() {
        LoginThrottle throttle = new LoginThrottle(props(HASH, 3, 100), Clock.systemUTC());
        assertThat(throttle.tryAttempt("a")).isTrue();
        assertThat(throttle.tryAttempt("a")).isTrue();
        assertThat(throttle.tryAttempt("a")).isTrue();
        assertThat(throttle.tryAttempt("a")).isFalse();
        assertThat(throttle.tryAttempt("b")).isTrue();
    }

    @Test
    void successClearsTheVisitorsCount() {
        LoginThrottle throttle = new LoginThrottle(props(HASH, 2, 100), Clock.systemUTC());
        throttle.tryAttempt("a");
        throttle.tryAttempt("a");
        throttle.succeeded("a");
        assertThat(throttle.tryAttempt("a")).isTrue();
    }

    @Test
    void locksOutEveryoneAfterTooManyAttemptsOverall() {
        LoginThrottle throttle = new LoginThrottle(props(HASH, 5, 3), Clock.systemUTC());
        assertThat(throttle.tryAttempt("a")).isTrue();
        assertThat(throttle.tryAttempt("b")).isTrue();
        assertThat(throttle.tryAttempt("c")).isTrue();
        assertThat(throttle.tryAttempt("d")).isFalse();
    }

    @Test
    void lockoutEndsAfterTheWindow() {
        MutableClock clock = new MutableClock();
        LoginThrottle throttle = new LoginThrottle(props(HASH, 1, 100), clock);
        assertThat(throttle.tryAttempt("a")).isTrue();
        assertThat(throttle.tryAttempt("a")).isFalse();
        clock.now = clock.now.plus(Duration.ofMinutes(16));
        assertThat(throttle.tryAttempt("a")).isTrue();
    }

    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-03T09:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
