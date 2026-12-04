package uk.co.rajdurbar.api.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.util.UrlPathHelper;

/**
 * The path as Spring MVC routes it: decoded, with {@code ;params} removed.
 * Filters must match on this, not {@code getRequestURI()}, or
 * {@code /api/bookings;x=1} reaches the controller while skipping the filter.
 */
final class RequestPaths {

    private RequestPaths() {}

    static String of(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }
}
