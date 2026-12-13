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
 */
@ConfigurationProperties("app")
public record AppProperties(
        @DefaultValue("") String originVerifySecret,
        @DefaultValue("2") int trustedProxyHops,
        @DefaultValue("Europe/London") ZoneId timeZone,
        @DefaultValue RateLimit bookingRateLimit) {

    public record RateLimit(@DefaultValue("5") int maxRequests, @DefaultValue("10m") Duration window) {}
}
