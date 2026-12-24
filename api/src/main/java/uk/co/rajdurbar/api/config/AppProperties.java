package uk.co.rajdurbar.api.config;

import java.time.Duration;
import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings under {@code app.*}.
 *
 * @param originVerifySecret value CloudFront sends in {@code X-Origin-Verify}; may only be blank
 *     with the {@code local} profile, which then skips the check
 * @param trustedProxyHops proxies that append to {@code X-Forwarded-For} in front of the app
 *     (CloudFront, then the load balancer = 2); used to find the visitor's real IP
 * @param timeZone the restaurant's time zone; all booking rules use it
 * @param bookingRateLimit per-IP limit on {@code POST /api/bookings}
 * @param staff the shared staff sign-in
 * @param email guest booking emails
 */
@ConfigurationProperties("app")
public record AppProperties(
        @DefaultValue("") String originVerifySecret,
        @DefaultValue("2") int trustedProxyHops,
        @DefaultValue("Europe/London") ZoneId timeZone,
        @DefaultValue RateLimit bookingRateLimit,
        @DefaultValue Staff staff,
        @DefaultValue Email email) {

    public record RateLimit(@DefaultValue("5") int maxRequests, @DefaultValue("10m") Duration window) {}

    /**
     * @param passwordHash Argon2id hash of the shared password; may only be blank with the
     *     {@code local} profile, which then disables staff sign-in
     * @param idleTimeout a session ends after this long without a request
     * @param maxAttemptsPerVisitor sign-in attempts allowed per IP in {@code attemptWindow}
     * @param maxAttemptsOverall sign-in attempts allowed from everyone in {@code attemptWindow},
     *     against guessing from many IPs; high enough that one person can't easily lock staff out
     */
    public record Staff(
            @DefaultValue("") String passwordHash,
            @DefaultValue("12h") Duration idleTimeout,
            // The Admin login can change prices, hours and the Staff password, so it times out sooner.
            @DefaultValue("1h") Duration adminIdleTimeout,
            // Check a new Staff password against Have I Been Pwned (off in tests: no network).
            @DefaultValue("true") boolean pwnedCheck,
            @DefaultValue("5") int maxAttemptsPerVisitor,
            @DefaultValue("100") int maxAttemptsOverall,
            @DefaultValue("15m") Duration attemptWindow) {}

    /**
     * @param from sender shown to guests; replies go to this M365 mailbox
     * @param sender {@code ses}, or {@code log} with the {@code local} profile only
     * @param region SES region (London, where the domain identity is verified)
     * @param pollInterval how often queued emails are sent
     */
    public record Email(
            @DefaultValue("Raj Durbar <info@rajdurbar.co.uk>") String from,
            @DefaultValue("ses") String sender,
            @DefaultValue("eu-west-2") String region,
            @DefaultValue("30s") Duration pollInterval,
            // The website address for images in the emails, with no "/" at the end.
            @DefaultValue("https://rajdurbar.co.uk") String assetBaseUrl) {}
}
