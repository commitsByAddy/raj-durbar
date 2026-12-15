package uk.co.rajdurbar.api.staff;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Requires a live staff session for {@code /api/staff/**} (see StaffWebConfig).
 * An interceptor, not a filter, so it matches paths exactly as Spring routes
 * them and no odd spelling of a staff URL reaches a controller unchecked.
 */
class StaffAuthInterceptor implements HandlerInterceptor {

    private final StaffSessions sessions;

    StaffAuthInterceptor(StaffSessions sessions) {
        this.sessions = sessions;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String token = StaffCookie.read(request);
        if (sessions.touch(token)) {
            response.addHeader(HttpHeaders.SET_COOKIE, StaffCookie.issue(token, sessions.idleTimeout()));
            return true;
        }
        if (token != null) {
            response.addHeader(HttpHeaders.SET_COOKIE, StaffCookie.clear());
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"message\":\"Please sign in.\"}");
        return false;
    }
}
