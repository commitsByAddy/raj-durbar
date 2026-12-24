package uk.co.rajdurbar.api.staff;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.HandlerInterceptor;

import uk.co.rajdurbar.api.web.Problems;

/**
 * Requires a live staff session for {@code /api/staff/**} (see StaffWebConfig),
 * and puts its {@link StaffRole} on the request. An interceptor, not a filter,
 * so it matches paths exactly as Spring routes them and no odd spelling of a
 * staff URL reaches a controller unchecked.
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
        Optional<StaffRole> role = sessions.touch(token);
        if (role.isPresent()) {
            request.setAttribute(StaffRole.ATTRIBUTE, role.get());
            response.addHeader(HttpHeaders.SET_COOKIE, StaffCookie.issue(token, sessions.idleTimeout(role.get())));
            return true;
        }
        if (token != null) {
            response.addHeader(HttpHeaders.SET_COOKIE, StaffCookie.clear());
        }
        Problems.write(request, response, HttpStatus.UNAUTHORIZED, "sign-in-needed", "Please sign in",
                "Please sign in.");
        return false;
    }
}
