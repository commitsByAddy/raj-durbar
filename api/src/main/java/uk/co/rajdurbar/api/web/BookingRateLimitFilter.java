package uk.co.rajdurbar.api.web;

import java.io.IOException;
import java.time.Clock;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import uk.co.rajdurbar.api.config.AppProperties;

/** Per-IP limit on {@code POST /api/bookings}; returns 429, which the form turns into "please call us". */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class BookingRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(BookingRateLimitFilter.class);

    private final RateLimiter limiter;
    private final AppProperties props;

    public BookingRateLimitFilter(AppProperties props, Clock clock) {
        this.props = props;
        this.limiter = new RateLimiter(props.bookingRateLimit().maxRequests(), props.bookingRateLimit().window(), clock);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && "/api/bookings".equals(RequestPaths.of(request)));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!limiter.tryAcquire(ClientIp.of(request, props.trustedProxyHops()))) {
            log.warn("Booking rate limit hit");  // no IP in logs: it's personal data
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(props.bookingRateLimit().window().toSeconds()));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"message\":\"Too many requests. Please call us on 01932 348400 to book.\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    @Scheduled(fixedDelayString = "PT10M")
    void evictIdle() {
        limiter.evictIdle();
    }
}
