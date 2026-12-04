package dev.irmahs.leaderboard.security;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ForeignSessionCookieFilterTest {

    private static final String OURS =
            Base64.getEncoder().encodeToString("6f1c2a8e-3b4d-4e5f-9a0b-1c2d3e4f5a6b".getBytes(StandardCharsets.UTF_8));

    /** The cookies the rest of the app sees after the filter. */
    private static Cookie[] seen(Cookie... cookies) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (cookies.length > 0) {
            request.setCookies(cookies);
        }
        MockFilterChain chain = new MockFilterChain();
        new ForeignSessionCookieFilter().doFilter(request, new MockHttpServletResponse(), chain);
        return ((HttpServletRequest) chain.getRequest()).getCookies();
    }

    @Test
    void ourSessionIdsAreUuidsInBase64() {
        assertThat(ForeignSessionCookieFilter.isOurs(OURS)).isTrue();
        assertThat(ForeignSessionCookieFilter.isOurs("AAAAAAAA")).isFalse();
        assertThat(ForeignSessionCookieFilter.isOurs("1A2B3C4D5E6F7A8B9C0D1E2F3A4B5C6D"))
                .isFalse();
        assertThat(ForeignSessionCookieFilter.isOurs("not base64!")).isFalse();
    }

    @Test
    void keepsOurSessionCookieAndTheOtherCookies() throws Exception {
        Cookie session = new Cookie("JSESSIONID", OURS);
        Cookie xsrf = new Cookie("XSRF-TOKEN", "token");

        assertThat(seen(session, xsrf)).containsExactly(session, xsrf);
    }

    @Test
    void hidesASessionCookieThatIsntOurs() throws Exception {
        Cookie xsrf = new Cookie("XSRF-TOKEN", "token");

        assertThat(seen(new Cookie("JSESSIONID", "AAAAAAAA"), xsrf)).containsExactly(xsrf);
        assertThat(seen(new Cookie("JSESSIONID", "AAAAAAAA"))).isNull();
    }

    @Test
    void letsARequestWithoutCookiesThrough() throws Exception {
        assertThat(seen()).isNull();
    }
}
