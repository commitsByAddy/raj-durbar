package uk.co.rajdurbar.api.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class RateLimitAndClientIpTest {

    /** A clock the test can move forward. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-03T09:00:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }

    @Test
    void allowsUpToTheLimitPerKeyThenRecoversAfterTheWindow() {
        TestClock clock = new TestClock();
        RateLimiter limiter = new RateLimiter(3, Duration.ofMinutes(10), clock);
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("a")).isTrue();
        }
        assertThat(limiter.tryAcquire("a")).isFalse();
        assertThat(limiter.tryAcquire("b")).isTrue();

        clock.now = clock.now.plus(Duration.ofMinutes(10)).plusSeconds(1);
        assertThat(limiter.tryAcquire("a")).isTrue();
    }

    @Test
    void evictsIdleKeys() {
        TestClock clock = new TestClock();
        RateLimiter limiter = new RateLimiter(1, Duration.ofMinutes(1), clock);
        limiter.tryAcquire("a");
        clock.now = clock.now.plus(Duration.ofMinutes(2));
        limiter.evictIdle();
        assertThat(limiter.tryAcquire("a")).isTrue();
    }

    @Test
    void takesTheVisitorFromBehindTheTrustedProxies() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.0.9");
        // client-supplied junk, visitor (added by CloudFront), CloudFront edge (added by the ALB)
        req.addHeader("X-Forwarded-For", "6.6.6.6, 81.2.69.160, 130.176.0.1");
        assertThat(ClientIp.of(req, 2)).isEqualTo("81.2.69.160");

        MockHttpServletRequest direct = new MockHttpServletRequest();
        direct.setRemoteAddr("10.0.0.9");
        assertThat(ClientIp.of(direct, 2)).isEqualTo("10.0.0.9");

        // One entry can't have come through both proxies, so it isn't trusted.
        MockHttpServletRequest forged = new MockHttpServletRequest();
        forged.setRemoteAddr("10.0.0.9");
        forged.addHeader("X-Forwarded-For", "6.6.6.6");
        assertThat(ClientIp.of(forged, 2)).isEqualTo("10.0.0.9");
    }
}
