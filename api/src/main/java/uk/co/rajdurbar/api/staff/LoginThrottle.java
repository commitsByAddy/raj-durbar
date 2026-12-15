package uk.co.rajdurbar.api.staff;

import java.time.Clock;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import uk.co.rajdurbar.api.config.AppProperties;
import uk.co.rajdurbar.api.web.RateLimiter;

/**
 * Sign-in lockout. Every attempt counts, and is counted before the password
 * is checked, so firing many guesses at once doesn't get past the limit. A
 * successful sign-in clears that visitor's count.
 * <p>
 * Two limits: per visitor IP, and overall (against guessing from many IPs).
 * Both are in memory, per task, like the booking limit.
 */
@Component
public class LoginThrottle {

    private static final String EVERYONE = "*";

    private final RateLimiter perVisitor;
    private final RateLimiter overall;

    public LoginThrottle(AppProperties props, Clock clock) {
        AppProperties.Staff staff = props.staff();
        this.perVisitor = new RateLimiter(staff.maxAttemptsPerVisitor(), staff.attemptWindow(), clock);
        this.overall = new RateLimiter(staff.maxAttemptsOverall(), staff.attemptWindow(), clock);
    }

    /** Records an attempt; false means locked out, so don't check the password. */
    public boolean tryAttempt(String visitorIp) {
        return perVisitor.tryAcquire(visitorIp) && overall.tryAcquire(EVERYONE);
    }

    public void succeeded(String visitorIp) {
        perVisitor.reset(visitorIp);
    }

    @Scheduled(fixedDelayString = "PT10M")
    void evictIdle() {
        perVisitor.evictIdle();
        overall.evictIdle();
    }
}
