package uk.co.rajdurbar.api.staff;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.HandlerInterceptor;

import uk.co.rajdurbar.api.web.Problems;

/**
 * Admin-only paths (StaffWebConfig.ADMIN_PATHS): the menu, opening hours,
 * offers, the Staff password and the history. Runs after
 * {@link StaffAuthInterceptor}. A Staff session gets 404, not 403: the
 * business does not want to show that an Admin area exists.
 */
class AdminOnlyInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (request.getAttribute(StaffRole.ATTRIBUTE) == StaffRole.ADMIN) {
            return true;
        }
        Problems.write(request, response, HttpStatus.NOT_FOUND, "not-found", "Not found",
                "We couldn't find that. Please refresh.");
        return false;
    }
}
