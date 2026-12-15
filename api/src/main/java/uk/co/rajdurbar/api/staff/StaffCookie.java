package uk.co.rajdurbar.api.staff;

import java.time.Duration;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;

/**
 * The staff session cookie: HttpOnly, Secure, SameSite=Strict (hld.md 4).
 * The {@code __Host-} prefix makes browsers refuse it unless it's Secure,
 * host-only and path {@code /}, so a subdomain can't plant or overwrite it.
 * SameSite=Strict is also the CSRF protection: the site and the API share
 * one origin, so no other site's page can send the cookie.
 */
final class StaffCookie {

    static final String NAME = "__Host-rd_staff";

    private StaffCookie() {}

    static String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie c : cookies) {
                if (NAME.equals(c.getName())) {
                    return c.getValue();
                }
            }
        }
        return null;
    }

    /** Lasts as long as the idle timeout; re-sent on each request so the two expire together. */
    static String issue(String token, Duration maxAge) {
        return base(token).maxAge(maxAge).build().toString();
    }

    static String clear() {
        return base("").maxAge(0).build().toString();
    }

    private static ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value).httpOnly(true).secure(true).sameSite("Strict").path("/");
    }
}
