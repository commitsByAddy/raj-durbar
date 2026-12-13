package uk.co.rajdurbar.api.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The visitor's IP address. Each trusted proxy (CloudFront, then the load
 * balancer) appends the address it received the request from to
 * {@code X-Forwarded-For}, so the visitor is {@code trustedHops} entries from
 * the right. Anything further left was supplied by the client and can't be
 * trusted.
 */
public final class ClientIp {

    private ClientIp() {}

    public static String of(HttpServletRequest request, int trustedHops) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff == null || xff.isBlank() || trustedHops <= 0) {
            return request.getRemoteAddr();
        }
        String[] hops = xff.split(",");
        int index = hops.length - trustedHops;
        // Fewer entries than proxies means the request didn't come through them: don't trust the header.
        return index >= 0 ? hops[index].strip() : request.getRemoteAddr();
    }
}
