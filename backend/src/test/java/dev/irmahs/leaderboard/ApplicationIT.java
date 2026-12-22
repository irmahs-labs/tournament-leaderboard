package dev.irmahs.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Starts the whole app against a real Postgres, with Flyway running for real. Skipped where
 * Docker isn't available; CI runners have it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class ApplicationIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    MockMvc mockMvc;

    @Test
    void startsAndReportsHealthy() {
        assertThat(mvc.get().uri("/actuator/health"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("UP");
    }

    @Test
    void letsBrowsersKeepTheHashedFilesButNotThePage() throws Exception {
        String script =
                new PathMatchingResourcePatternResolver().getResources("classpath:/static/main-*.js")[0].getFilename();

        assertThat(mvc.get().uri("/" + script))
                .hasStatusOk()
                .headers()
                .hasValue("Cache-Control", "max-age=31536000, public, immutable");
        assertThat(mvc.get().uri("/org/alsace-arena"))
                .hasStatusOk()
                .headers()
                .hasValue("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate");
    }

    @Test
    void servesTheVersion() {
        assertThat(mvc.get().uri("/api/version"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.version")
                .isNotNull();
    }

    @Test
    void streamsTheOnlineCountToAnyone() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/online"))
                .andExpect(request().asyncStarted())
                .andReturn();

        assertThat(result.getResponse().getContentType()).startsWith("text/event-stream");
        assertThat(result.getResponse().getContentAsString())
                .contains("event:online")
                .containsPattern("data:\\d+");
    }

    @Test
    void servesTheAngularApp() {
        assertThat(mvc.get().uri("/index.html")).hasStatusOk().bodyText().contains("<app-root");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/org/alsace-arena", "/api/version", "/api/me"})
    void letsPagesRunOnlyTheSitesOwnScripts(String address) {
        String policy = policyOf(address);

        assertThat(policy)
                .contains("default-src 'self';", "frame-ancestors 'none'")
                .containsPattern("script-src 'self' 'nonce-[A-Za-z0-9+/]{22}==';");
        assertThat(policyOf(address)).as("a nonce is used once").isNotEqualTo(policy);
    }

    private String policyOf(String address) {
        return mvc.get().uri(address).exchange().getResponse().getHeader("Content-Security-Policy");
    }

    /** The policy blocks a script inside the page, so the build mustn't put any there. */
    @Test
    void theBuiltPageHasNoScriptInsideIt() {
        assertThat(mvc.get().uri("/index.html"))
                .bodyText()
                .containsPattern("<script [^>]*src=")
                .doesNotContainPattern("<script(?![^>]* src=)")
                .doesNotContainPattern("<[^>]+ on[a-z]+=");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/org/alsace-arena",
                "/org/alsace-arena/matches",
                "/org/alsace-arena/matches/3/4",
                "/not-found",
                "/platform",
                "/platform/bug-reports",
                "/report-a-bug",
                "/account",
                "/join",
                "/join/K7QM-4FXP",
                "/sign-in",
                "/help",
                "/legal",
                "/privacy",
                "/cookies",
                "/terms"
            })
    void servesTheAngularAppForItsOwnAddresses(String address) {
        assertThat(mvc.get().uri(address)).hasStatusOk().hasForwardedUrl("/index.html");
    }

    @Test
    void leavesTheApiAlone() {
        assertThat(mvc.get().uri("/api/orgs/nowhere")).hasStatus(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/nope", "/nope/deeper", "/org"})
    void sendsABrowserOnAnUnknownAddressToTheNotFoundPage(String address) {
        assertThat(mvc.get().uri(address).accept(MediaType.TEXT_HTML))
                .hasStatus(404)
                .hasForwardedUrl("/index.html");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/nope", "/nope.js", "/actuator/nope"})
    void neverAnswersApiCallsAndFilesWithThePage(String address) {
        assertThat(mvc.get().uri(address).accept(MediaType.TEXT_HTML, MediaType.ALL))
                .hasForwardedUrl(null);
    }

    @Test
    void answersAnUnknownAddressWithAProblemOutsideABrowser() {
        assertThat(mvc.get().uri("/nope").accept(MediaType.APPLICATION_JSON))
                .hasStatus(404)
                .hasForwardedUrl(null);
    }
}
