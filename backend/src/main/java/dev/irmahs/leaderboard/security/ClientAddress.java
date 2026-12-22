package dev.irmahs.leaderboard.security;

import jakarta.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * The address a request really comes from, for per-address limits.
 *
 * <p>Requests reach the app through Cloudflare, then the shared Caddy. Caddy trusts no proxy, so
 * the X-Forwarded-For it passes on, and with it {@link HttpServletRequest#getRemoteAddr()}, is
 * Cloudflare's server, shared by many visitors. Cloudflare puts the visitor's own address in
 * CF-Connecting-IP, so that comes first; without it (tests, running locally) the connection's
 * address is used.
 *
 * <p>An IPv6 address counts as its first half, its /64 network: that's what one home or phone gets,
 * with billions of addresses in it to change to at will.
 */
public final class ClientAddress {

    static final String CLOUDFLARE_HEADER = "CF-Connecting-IP";

    /** Longer than any IPv6 address: anything longer isn't an address. */
    private static final int MAX_LENGTH = 45;

    private static final Pattern IPV6 = Pattern.compile("[0-9A-Fa-f.]*:[0-9A-Fa-f:.]*");
    private static final int NETWORK_BYTES = 8;

    private ClientAddress() {}

    public static String of(HttpServletRequest request) {
        String cloudflare = request.getHeader(CLOUDFLARE_HEADER);
        if (cloudflare != null) {
            String address = cloudflare.strip();
            if (!address.isEmpty() && address.length() <= MAX_LENGTH) {
                return network(address);
            }
        }
        return network(request.getRemoteAddr());
    }

    private static String network(String address) {
        if (!IPV6.matcher(address).matches()) {
            return address;
        }
        try {
            // Never looks a name up: only an address has colons.
            InetAddress parsed = InetAddress.getByName(address);
            return parsed instanceof Inet6Address
                    ? HexFormat.ofDelimiter(":").formatHex(parsed.getAddress(), 0, NETWORK_BYTES)
                    : parsed.getHostAddress();
        } catch (UnknownHostException notAnAddress) {
            return address;
        }
    }
}
