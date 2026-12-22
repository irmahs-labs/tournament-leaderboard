package dev.irmahs.leaderboard.security;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitTest {

    @Test
    void allowsUpToTheLimitPerAddressThenRefusesUntilTheWindowPasses() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-01T20:00:00Z"));
        RateLimit limit = new RateLimit(2, Duration.ofMinutes(1), clock);

        assertThat(limit.allow("192.0.2.1")).isTrue();
        assertThat(limit.allow("192.0.2.1")).isTrue();
        assertThat(limit.allow("192.0.2.1")).isFalse();
        assertThat(limit.allow("192.0.2.2")).as("another address").isTrue();

        clock.now = clock.now.plusSeconds(61);
        assertThat(limit.allow("192.0.2.1")).isTrue();
    }

    @Test
    void askingAgainWhileRefusedDoesNotMakeTheWaitLonger() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-01T20:00:00Z"));
        RateLimit limit = new RateLimit(1, Duration.ofMinutes(1), clock);
        assertThat(limit.allow("192.0.2.1")).isTrue();

        clock.now = clock.now.plusSeconds(59);
        assertThat(limit.allow("192.0.2.1")).isFalse();

        clock.now = clock.now.plusSeconds(1);
        assertThat(limit.allow("192.0.2.1")).isTrue();
        assertThat(limit.allow("192.0.2.1")).as("a new window counts from zero").isFalse();
    }

    @Test
    void whenTooManyAddressesAreKeptOnlyFinishedWindowsAreDropped() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-01T20:00:00Z"));
        RateLimit limit = new RateLimit(1, Duration.ofMinutes(1), clock);
        fill(limit, 9_999);
        clock.now = clock.now.plusSeconds(30);
        assertThat(limit.allow("192.0.2.1")).isTrue();

        clock.now = clock.now.plusSeconds(30);
        assertThat(limit.allow("192.0.2.2")).isTrue();
        assertThat(limit.allow("192.0.2.1")).as("its window still runs").isFalse();
    }

    @Test
    void whenTooManyAddressesAreAllInTheirWindowEveryoneStartsAgain() {
        RateLimit limit =
                new RateLimit(1, Duration.ofMinutes(1), new MutableClock(Instant.parse("2026-12-01T20:00:00Z")));
        assertThat(limit.allow("192.0.2.1")).isTrue();
        fill(limit, 9_999);

        assertThat(limit.allow("192.0.2.2")).isTrue();
        assertThat(limit.allow("192.0.2.1")).isTrue();
    }

    @Test
    void theAddressIsCloudflaresVisitorNotTheProxy() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.70.1.1");
        assertThat(ClientAddress.of(request)).isEqualTo("172.70.1.1");

        request.addHeader("CF-Connecting-IP", " 203.0.113.9 ");
        assertThat(ClientAddress.of(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void anOversizedHeaderIsIgnored() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.70.1.1");
        request.addHeader("CF-Connecting-IP", "x".repeat(46));
        assertThat(ClientAddress.of(request)).isEqualTo("172.70.1.1");
    }

    @Test
    void theFilterLimitsSignInWritesAndReadsApart() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(
                new RateLimit(1, Duration.ofMinutes(1)),
                new RateLimit(1, Duration.ofMinutes(1)),
                new RateLimit(1, Duration.ofMinutes(1)));

        assertThat(status(filter, "GET", "/oauth2/authorization/google")).isEqualTo(200);
        assertThat(status(filter, "GET", "/oauth2/authorization/google")).isEqualTo(429);
        assertThat(status(filter, "PUT", "/api/me/identity")).isEqualTo(200);
        assertThat(status(filter, "DELETE", "/api/me")).isEqualTo(429);
        assertThat(status(filter, "GET", "/api/ranks")).isEqualTo(200);
        assertThat(status(filter, "GET", "/api/ranks")).isEqualTo(429);
        assertThat(status(filter, "GET", "/org/alsace-arena"))
                .as("pages aren't limited")
                .isEqualTo(200);
        assertThat(status(filter, "GET", "/org/alsace-arena")).isEqualTo(200);
    }

    @Test
    void refusalsSayWhenToTryAgain() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new RateLimitProperties(null, null, 0));
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/api/ranks"), response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("60");
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
    }

    /** One request from each of so many addresses. */
    private static void fill(RateLimit limit, int addresses) {
        for (int i = 0; i < addresses; i++) {
            limit.allow("10.0." + i / 256 + "." + i % 256);
        }
    }

    private static int status(RateLimitFilter filter, String method, String uri) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();
        filter.doFilter(request(method, uri), response, chain);
        return response.getStatus();
    }

    private static MockHttpServletRequest request(String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.addHeader("CF-Connecting-IP", "198.51.100.4");
        return request;
    }

    private static final class MutableClock extends Clock {

        Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
