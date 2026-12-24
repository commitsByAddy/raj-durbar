package uk.co.rajdurbar.api.staff;

import java.util.Optional;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * The two staff logins (requirements.md 2.4). STAFF: bookings only. ADMIN:
 * bookings, the menu, opening hours, offers and the Staff password.
 */
public enum StaffRole {
    ADMIN,
    STAFF;

    /** The request attribute that {@link StaffAuthInterceptor} sets. */
    static final String ATTRIBUTE = StaffRole.class.getName();

    /** The role of the signed-in login of the current request. Only for /api/staff/** controllers. */
    public static StaffRole current() {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        Object role = request == null ? null : request.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        return Optional.ofNullable((StaffRole) role)
                .orElseThrow(() -> new IllegalStateException("No staff role: the request did not pass StaffAuthInterceptor"));
    }

    /** True if the current request is signed in with {@code role}. False if it has no role. */
    public static boolean is(StaffRole role) {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        return request != null && request.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) == role;
    }

    /** "Admin", "Staff": how the staff screen shows it. */
    public String label() {
        return this == ADMIN ? "Admin" : "Staff";
    }
}
