package uk.co.rajdurbar.api.email;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import uk.co.rajdurbar.api.config.AppProperties;

@Configuration(proxyBeanMethods = false)
class EmailConfig {

    /**
     * SES unless {@code app.email.sender=log}, which only the {@code local}
     * profile may use: fail closed, so AWS never silently skips guest emails.
     */
    @Bean
    EmailSender emailSender(AppProperties props, Environment env) {
        AppProperties.Email email = props.email();
        if ("log".equals(email.sender())) {
            if (!env.matchesProfiles("local")) {
                throw new IllegalStateException(
                        "app.email.sender=log (EMAIL_SENDER) is only allowed with the 'local' profile.");
            }
            return new LoggingEmailSender();
        }
        if (!"ses".equals(email.sender())) {
            throw new IllegalStateException("app.email.sender must be 'ses' or 'log', not '" + email.sender() + "'.");
        }
        SesV2Client ses = SesV2Client.builder().region(Region.of(email.region())).build();
        return new SesEmailSender(ses, email.from());
    }
}
