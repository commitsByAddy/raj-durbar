package uk.co.rajdurbar.api.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import uk.co.rajdurbar.api.config.AppProperties;

public class EmailConfigTest {

    /** The defaults from AppProperties, for tests that build it by hand. */
    public static final AppProperties.Email EMAIL =
            new AppProperties.Email("Raj Durbar <info@rajdurbar.co.uk>", "ses", "eu-west-2", Duration.ofSeconds(30),
                    "https://rajdurbar.co.uk");

    private static AppProperties props(String sender) {
        return new AppProperties("", 2, ZoneId.of("Europe/London"),
                new AppProperties.RateLimit(5, Duration.ofMinutes(10)),
                new AppProperties.Staff("", Duration.ofHours(12), Duration.ofHours(1), false, 5, 100, Duration.ofMinutes(15)),
                new AppProperties.Email(EMAIL.from(), sender, EMAIL.region(), EMAIL.pollInterval(), EMAIL.assetBaseUrl()));
    }

    @Test
    void sendsThroughSesByDefault() {
        assertThat(new EmailConfig().emailSender(props("ses"), new MockEnvironment()))
                .isInstanceOf(SesEmailSender.class);
    }

    @Test
    void onlyLocalDevelopmentMayLogInsteadOfSending() {
        assertThatThrownBy(() -> new EmailConfig().emailSender(props("log"), new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("local");
        MockEnvironment local = new MockEnvironment();
        local.setActiveProfiles("local");
        assertThat(new EmailConfig().emailSender(props("log"), local)).isInstanceOf(LoggingEmailSender.class);
    }

    @Test
    void refusesAnUnknownSender() {
        assertThatThrownBy(() -> new EmailConfig().emailSender(props("smtp"), new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class);
    }
}
