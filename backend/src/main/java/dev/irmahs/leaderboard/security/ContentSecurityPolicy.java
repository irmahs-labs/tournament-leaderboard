package dev.irmahs.leaderboard.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Base64;
import org.springframework.security.crypto.keygen.BytesKeyGenerator;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.security.web.header.HeaderWriter;

/**
 * Tells browsers what a page may load and run: this site's own files and nothing else. If someone
 * ever managed to slip a script into a page, browsers wouldn't run it or send anything elsewhere.
 *
 * <ul>
 *   <li>No script written inside a page runs, so angular.json keeps the build from adding one. The
 *       one exception has the answer's nonce, a code nobody can guess: none of the app's pages use
 *       it, but Cloudflare reads it here and puts it on the bot check it adds to them.
 *   <li>Styles may be inside the page: Angular adds each component's that way.
 *   <li>No other site can show this one in a frame, or receive its forms.
 * </ul>
 *
 * <p>An answer that sets its own policy keeps it: a logo's is stricter, as an SVG can hold a script.
 */
class ContentSecurityPolicy implements HeaderWriter {

    static final String HEADER = "Content-Security-Policy";

    private static final String POLICY = String.join(
            "; ",
            "default-src 'self'",
            "script-src 'self' 'nonce-%s'",
            "style-src 'self' 'unsafe-inline'",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    private final BytesKeyGenerator nonces = KeyGenerators.secureRandom(16);

    @Override
    public void writeHeaders(HttpServletRequest request, HttpServletResponse response) {
        if (response.containsHeader(HEADER)) {
            return;
        }
        String nonce = Base64.getEncoder().encodeToString(nonces.generateKey());
        response.setHeader(HEADER, POLICY.formatted(nonce));
    }
}
