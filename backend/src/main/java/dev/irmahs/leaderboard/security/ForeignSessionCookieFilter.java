package dev.irmahs.leaderboard.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Hides any JSESSIONID cookie that isn't one of ours, so the session lookup never sees it.
 *
 * <p>Our session cookie holds a session id, a UUID, in Base64 (see {@link SessionConfig}). A
 * browser can also send a JSESSIONID set by another app, on irmahs.dev or before this one. Read as
 * Base64, it can hold a zero byte, which Postgres refuses in the lookup: every page then failed
 * with a 500, error page included, until the person cleared their cookies. Without it, they're
 * simply not signed in. Runs before Spring Session's filter.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
class ForeignSessionCookieFilter extends OncePerRequestFilter {

    static final String COOKIE = "JSESSIONID";

    private static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Cookie[] cookies = request.getCookies();
        if (cookies == null || Arrays.stream(cookies).allMatch(ForeignSessionCookieFilter::kept)) {
            chain.doFilter(request, response);
            return;
        }
        Cookie[] ours =
                Arrays.stream(cookies).filter(ForeignSessionCookieFilter::kept).toArray(Cookie[]::new);
        chain.doFilter(
                new HttpServletRequestWrapper(request) {
                    @Override
                    public Cookie[] getCookies() {
                        return ours.length == 0 ? null : ours.clone();
                    }
                },
                response);
    }

    /** Every cookie but a JSESSIONID that doesn't hold one of our session ids. */
    private static boolean kept(Cookie cookie) {
        return !COOKIE.equals(cookie.getName()) || isOurs(cookie.getValue());
    }

    /** Whether a session cookie's value is a session id of ours: a UUID, in Base64. */
    static boolean isOurs(String value) {
        try {
            String id = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
            return UUID.matcher(id).matches();
        } catch (IllegalArgumentException notBase64) {
            return false;
        }
    }
}
