package dev.irmahs.leaderboard;

import static dev.irmahs.leaderboard.AdminTestSupport.ADMIN;
import static dev.irmahs.leaderboard.AdminTestSupport.NOBODY;
import static dev.irmahs.leaderboard.AdminTestSupport.PLAYER;
import static dev.irmahs.leaderboard.AdminTestSupport.as;
import static dev.irmahs.leaderboard.AdminTestSupport.call;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import dev.irmahs.leaderboard.accounts.AccountService;
import dev.irmahs.leaderboard.accounts.GoogleProfile;
import dev.irmahs.leaderboard.organizations.Organization;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Bug reports from the footer, and the platform admin's screen for them. Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class BugReportsIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    static final String SEND = "/api/bug-reports";
    static final String LIST = "/api/platform/bug-reports";
    static final OidcLoginRequestPostProcessor PLATFORM = as("google-platform");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    EntityManager em;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    AccountService accounts;

    @BeforeEach
    void seed() {
        Organization alsace = new Organization("alsace-arena", "Alsace Arena", "Spike Tournament");
        Organization lyon = new Organization("lyon-game-bar", "Lyon Game Bar", null);
        em.persist(alsace);
        em.persist(lyon);
        em.flush();
        AdminTestSupport.signInEveryone(accounts, em, jdbc, alsace, lyon);
        accounts.signIn(new GoogleProfile("google-platform", "platform@example.com", "Irma"));
        em.flush();
        em.clear();
    }

    @Test
    void someoneSignedInSendsOneAndThePlatformAdminReadsIt() {
        assertThat(
                        mvc.post()
                                .uri(SEND)
                                .with(PLAYER)
                                .with(csrf())
                                .header("User-Agent", "Firefox/140")
                                .contentType("application/json")
                                .content(
                                        "{\"message\": \"  The results page is empty  \", \"page\": \"/alsace-arena/results\"}"))
                .hasStatus(204);
        em.flush();
        em.clear();

        assertThat(call(mvc, HttpMethod.GET, LIST, null, PLATFORM))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        [{"message": "The results page is empty", "page": "/alsace-arena/results",
                          "browser": "Firefox/140", "email": "player@example.com", "name": "Player"}]""");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://evil.example",
                "//evil.example",
                "/\\\\evil.example",
                "/\\t/evil.example",
                "javascript:alert(1)",
                "org/alsace-arena"
            })
    void aPageOnAnotherSiteIsLeftOut(String page) {
        assertThat(call(mvc, HttpMethod.POST, SEND, "{\"message\": \"Broken\", \"page\": \"" + page + "\"}", PLAYER))
                .hasStatus(204);
        em.flush();
        em.clear();

        assertThat(call(mvc, HttpMethod.GET, LIST, null, PLATFORM))
                .bodyJson()
                .isLenientlyEqualTo("[{\"message\": \"Broken\", \"page\": null}]");
    }

    @Test
    void thePlatformAdminDeletesOneOnceDealtWith() {
        assertThat(call(mvc, HttpMethod.POST, SEND, "{\"message\": \"Broken\"}", PLAYER))
                .hasStatus(204);
        em.flush();
        Long id = jdbc.sql("SELECT id FROM bug_reports").query(Long.class).single();

        assertThat(call(mvc, HttpMethod.DELETE, LIST + "/" + id, null, ADMIN)).hasStatus(403);
        assertThat(call(mvc, HttpMethod.DELETE, LIST + "/" + id, null, PLATFORM))
                .hasStatus(204);
        em.flush();
        assertThat(call(mvc, HttpMethod.DELETE, LIST + "/" + id, null, PLATFORM))
                .hasStatus(404);
        assertThat(call(mvc, HttpMethod.GET, LIST, null, PLATFORM)).bodyJson().isStrictlyEqualTo("[]");
    }

    @Test
    void onlyThePlatformAdminSeesThem() {
        assertThat(call(mvc, HttpMethod.GET, LIST, null, null)).hasStatus(401);
        assertThat(call(mvc, HttpMethod.GET, LIST, null, ADMIN)).hasStatus(403);
        assertThat(call(mvc, HttpMethod.GET, LIST, null, NOBODY)).hasStatus(403);
    }

    @Test
    void sendingOneNeedsSignInAndAMessage() {
        assertThat(call(mvc, HttpMethod.POST, SEND, "{\"message\": \"Broken\"}", null))
                .hasStatus(401);
        assertThat(call(mvc, HttpMethod.POST, SEND, "{\"message\": \"   \"}", PLAYER))
                .hasStatus(400);
        assertThat(call(mvc, HttpMethod.POST, SEND, "{\"message\": \"" + "x".repeat(2001) + "\"}", PLAYER))
                .hasStatus(400);
        assertThat(call(mvc, HttpMethod.POST, SEND, "{\"page\": \"/\"}", PLAYER))
                .hasStatus(400);
    }

    @Test
    void fiveAnHourAtMost() {
        for (int i = 0; i < 5; i++) {
            assertThat(call(mvc, HttpMethod.POST, SEND, "{\"message\": \"Report " + i + "\"}", NOBODY))
                    .hasStatus(204);
        }
        assertThat(call(mvc, HttpMethod.POST, SEND, "{\"message\": \"One more\"}", NOBODY))
                .hasStatus(429);
        assertThat(call(mvc, HttpMethod.POST, SEND, "{\"message\": \"Someone else\"}", ADMIN))
                .hasStatus(204);
    }

    @Test
    void theyGoWithTheAccountThatSentThem() {
        assertThat(call(mvc, HttpMethod.POST, SEND, "{\"message\": \"Broken\"}", NOBODY))
                .hasStatus(204);
        em.flush();
        accounts.delete("google-nobody");
        assertThat(jdbc.sql("SELECT count(*) FROM bug_reports")
                        .query(Long.class)
                        .single())
                .isZero();
    }
}
