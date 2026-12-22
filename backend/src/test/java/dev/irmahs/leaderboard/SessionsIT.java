package dev.irmahs.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import dev.irmahs.leaderboard.accounts.AccountService;
import dev.irmahs.leaderboard.accounts.GoogleProfile;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Sign-in sessions kept in the database, so they outlive a deploy. Google is replaced by {@link
 * Google}; without a user-info-uri, the app doesn't ask the real one for the person's details.
 */
@SpringBootTest(properties = "spring.security.oauth2.client.provider.google.user-info-uri=")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class SessionsIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    SessionRepository<? extends Session> sessions;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MockMvcTester mvc;

    @Autowired
    AccountService accounts;

    @Autowired
    Google google;

    @AfterEach
    void forgetSessionsAndAccounts() {
        jdbc.sql("DELETE FROM spring_session").update();
        jdbc.sql("DELETE FROM app_users WHERE google_sub LIKE 'sessions-%'").update();
    }

    @Test
    void sessionsAreTheDatabaseOnes() {
        assertThat(sessions).isInstanceOf(JdbcIndexedSessionRepository.class);
    }

    @Test
    void aSignInIsKeptInTheDatabaseAndReadBack() {
        String id = StoredSignIn.save(sessions, "sessions-1");

        assertThat(jdbc.sql("SELECT count(*) FROM spring_session")
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
        SecurityContext context = sessions.findById(id).getAttribute(StoredSignIn.CONTEXT);
        assertThat(context.getAuthentication().getName()).isEqualTo("sessions-1");
    }

    @Test
    void aSignInNobodyFinishesIsKeptFifteenMinutes() {
        assertThat(mvc.get().uri("/oauth2/authorization/google")).hasStatus(302);

        assertThat(secondsKept()).isEqualTo(15 * 60);
    }

    @Test
    void finishingItKeepsTheSessionThirtyDays() {
        MvcTestResult start = mvc.get().uri("/oauth2/authorization/google").exchange();
        Map<String, String> sent = UriComponentsBuilder.fromUriString(
                        start.getResponse().getRedirectedUrl())
                .build()
                .getQueryParams()
                .toSingleValueMap();
        google.nonce = sent.get("nonce");

        MvcTestResult back = mvc.get()
                .uri("/login/oauth2/code/google")
                .param("code", "code")
                .param("state", UriUtils.decode(sent.get("state"), StandardCharsets.UTF_8))
                .cookie(start.getResponse().getCookie("JSESSIONID"))
                .exchange();

        assertThat(back).hasStatus(302).hasRedirectedUrl("/sign-in");
        assertThat(secondsKept()).isEqualTo(30 * 24 * 60 * 60);
        assertThat(mvc.get().uri("/api/me").cookie(back.getResponse().getCookie("JSESSIONID")))
                .bodyJson()
                .extractingPath("$.email")
                .isEqualTo("sessions-5@example.com");
    }

    /** How long the only session in the database is kept after its last request. */
    private int secondsKept() {
        return jdbc.sql("SELECT max_inactive_interval FROM spring_session")
                .query(Integer.class)
                .single();
    }

    /** Answers the app's own calls to Google, once someone comes back from its sign-in page. */
    @TestConfiguration
    static class Google {

        /** What the app asked Google to repeat, so an answer can't be used for another sign-in. */
        String nonce;

        @Bean
        OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokens() {
            return request -> OAuth2AccessTokenResponse.withToken("token")
                    .tokenType(OAuth2AccessToken.TokenType.BEARER)
                    .expiresIn(3600)
                    .scopes(Set.of("openid"))
                    .additionalParameters(Map.of("id_token", "id-token"))
                    .build();
        }

        @Bean
        JwtDecoderFactory<ClientRegistration> idTokens() {
            return client -> token -> Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .subject("sessions-5")
                    .claim("nonce", nonce)
                    .claim("email", "sessions-5@example.com")
                    .claim("email_verified", true)
                    .build();
        }
    }

    @Test
    void theSessionCookieSignsInAndSigningOutDeletesTheSession() {
        accounts.signIn(new GoogleProfile("sessions-2", "sessions-2@example.com", "Wren"));
        String id = StoredSignIn.save(sessions, "sessions-2");

        assertThat(mvc.get().uri("/api/me").cookie(StoredSignIn.cookie(id)))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.email")
                .isEqualTo("sessions-2@example.com");
        assertThat(mvc.post().uri("/api/logout").with(csrf()).cookie(StoredSignIn.cookie(id)))
                .hasStatus(204);

        assertThat(sessions.findById(id)).isNull();
        assertThat(mvc.get().uri("/api/me").cookie(StoredSignIn.cookie(id))).hasStatus(401);
    }

    @Test
    void aSessionThisVersionCantReadSignsOutInsteadOfFailing() {
        accounts.signIn(new GoogleProfile("sessions-3", "sessions-3@example.com", "Moth"));
        String id = StoredSignIn.save(sessions, "sessions-3");
        jdbc.sql("UPDATE spring_session_attributes SET attribute_bytes = :bytes")
                .param("bytes", new byte[] {(byte) 0xAC, (byte) 0xED, 0, 5, 's', 'r', 0, 9})
                .update();

        Session session = sessions.findById(id);

        assertThat(session).isNotNull();
        assertThat((Object) session.getAttribute(StoredSignIn.CONTEXT)).isNull();
        assertThat(mvc.get().uri("/api/me").cookie(StoredSignIn.cookie(id))).hasStatus(401);
    }

    @Test
    void aSessionCookieThatIsntOursIsIgnoredInsteadOfFailing() {
        // Base64 for zero bytes: Postgres refused it in the session lookup, and every page was a 500.
        Cookie foreign = new Cookie("JSESSIONID", "AAAAAAAA");

        assertThat(mvc.get().uri("/api/me").cookie(foreign)).hasStatus(401);
        assertThat(mvc.get().uri("/api/version").cookie(foreign)).hasStatusOk();
    }

    @Test
    void ourSessionCookieStillSignsInNextToAForeignOne() {
        accounts.signIn(new GoogleProfile("sessions-4", "sessions-4@example.com", "Kestrel"));
        String id = StoredSignIn.save(sessions, "sessions-4");

        assertThat(mvc.get().uri("/api/me").cookie(new Cookie("JSESSIONID", "AAAAAAAA"), StoredSignIn.cookie(id)))
                .hasStatusOk();
    }

    @Test
    void theSessionCookieOutlivesTheBrowserForThirtyDays() {
        // Starting a Google sign-in keeps where it's going in a new session, which sets the cookie.
        assertThat(mvc.get().uri("/oauth2/authorization/google"))
                .cookies()
                .hasCookieSatisfying("JSESSIONID", cookie -> {
                    assertThat(cookie.getMaxAge()).isEqualTo(30 * 24 * 60 * 60);
                    assertThat(cookie.isHttpOnly()).isTrue();
                });
    }
}
