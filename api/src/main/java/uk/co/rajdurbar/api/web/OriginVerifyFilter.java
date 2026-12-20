package uk.co.rajdurbar.api.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import uk.co.rajdurbar.api.config.AppProperties;

/**
 * Only CloudFront knows the {@code X-Origin-Verify} secret, so requests sent
 * straight to the load balancer are refused (hld.md 4). Applies to
 * {@code /api/**}; the load balancer's health check hits {@code /actuator/health}.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class OriginVerifyFilter extends OncePerRequestFilter {

    static final String HEADER = "X-Origin-Verify";

    private final byte[] secret;

    public OriginVerifyFilter(AppProperties props, Environment env) {
        this.secret = props.originVerifySecret().getBytes(StandardCharsets.UTF_8);
        // Fail closed: a missing secret in AWS must stop the app, not open the API to direct calls.
        if (secret.length == 0 && !env.matchesProfiles("local")) {
            throw new IllegalStateException(
                    "app.origin-verify-secret (ORIGIN_VERIFY_SECRET) is not set. Only the 'local' profile may run without it.");
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return secret.length == 0 || !RequestPaths.of(request).startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String sent = request.getHeader(HEADER);
        // Constant-time comparison so the secret can't be guessed byte by byte.
        if (sent == null || !MessageDigest.isEqual(secret, sent.getBytes(StandardCharsets.UTF_8))) {
            Problems.write(request, response, HttpStatus.FORBIDDEN, "forbidden", "Forbidden",
                    "This address only accepts requests through the website.");
            return;
        }
        chain.doFilter(request, response);
    }
}
