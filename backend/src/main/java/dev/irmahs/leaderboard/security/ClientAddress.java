package dev.irmahs.leaderboard.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The address a request really comes from, for per-address limits.
 *
 * <p>Requests reach the app through Cloudflare, then the shared Caddy. Caddy trusts no proxy, so
 * the X-Forwarded-For it passes on, and with it {@link HttpServletRequest#getRemoteAddr()}, is
 * Cloudflare's server, shared by many visitors. Cloudflare puts the visitor's own address in
 * CF-Connecting-IP, so that comes first; without it (tests, running locally) the connection's
 * address is used.
 */
public final class ClientAddress {

    static final String CLOUDFLARE_HEADER = "CF-Connecting-IP";

    /** Longer than any IPv6 address: anything longer isn't an address. */
    private static final int MAX_LENGTH = 45;

    private ClientAddress() {}

    public static String of(HttpServletRequest request) {
        String cloudflare = request.getHeader(CLOUDFLARE_HEADER);
        if (cloudflare != null) {
            String address = cloudflare.strip();
            if (!address.isEmpty() && address.length() <= MAX_LENGTH) {
                return address;
            }
        }
        return request.getRemoteAddr();
    }
}
