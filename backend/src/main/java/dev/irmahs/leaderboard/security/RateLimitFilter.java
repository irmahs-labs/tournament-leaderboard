package dev.irmahs.leaderboard.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limits each address (see {@link ClientAddress}) per minute: starting or finishing a Google
 * sign-in, changes through the API, and reading it. Over the limit, the answer is 429 with
 * Retry-After. Runs before Spring Security, which handles the sign-in addresses itself. The
 * Angular files aren't limited: Cloudflare keeps most of them.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@EnableConfigurationProperties(RateLimitProperties.class)
class RateLimitFilter extends OncePerRequestFilter {

    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    /** Matched as Spring matches its own addresses, so an encoded one (/%61pi/…) is limited too. */
    private static final RequestMatcher API_ADDRESSES = matching("/api/**");

    private static final RequestMatcher SIGN_IN_ADDRESSES =
            new OrRequestMatcher(matching("/oauth2/authorization/*"), matching("/login/oauth2/code/*"));

    private final RateLimit signIn;
    private final RateLimit writes;
    private final RateLimit reads;

    @Autowired
    RateLimitFilter(RateLimitProperties limits) {
        this(
                new RateLimit(limits.signIn(), MINUTE),
                new RateLimit(limits.writes(), MINUTE),
                new RateLimit(limits.reads(), MINUTE));
    }

    RateLimitFilter(RateLimit signIn, RateLimit writes, RateLimit reads) {
        this.signIn = signIn;
        this.writes = writes;
        this.reads = reads;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RateLimit limit = limitFor(request);
        if (limit != null && !limit.allow(ClientAddress.of(request))) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(MINUTE.toSeconds()));
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter()
                    .write(
                            "{\"status\":429,\"title\":\"Too Many Requests\",\"detail\":\"Too many requests: wait a minute\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private static RequestMatcher matching(String pattern) {
        return PathPatternRequestMatcher.withDefaults().matcher(pattern);
    }

    private RateLimit limitFor(HttpServletRequest request) {
        if (SIGN_IN_ADDRESSES.matches(request)) {
            return signIn;
        }
        if (API_ADDRESSES.matches(request)) {
            return SAFE_METHODS.contains(request.getMethod()) ? reads : writes;
        }
        return null;
    }
}
