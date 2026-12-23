package dev.irmahs.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;

import dev.irmahs.leaderboard.accounts.AccountService;
import dev.irmahs.leaderboard.accounts.GoogleProfile;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Bodies too large to read, on a real server: only there does one arrive without its size. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class RequestSizeIT {

    private static final int LIMIT = 1024 * 1024;

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @LocalServerPort
    int port;

    @Autowired
    AccountService accounts;

    @Autowired
    SessionRepository<? extends Session> sessions;

    private final HttpClient http =
            HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    private String cookie;

    @BeforeEach
    void signIn() {
        accounts.signIn(new GoogleProfile("google-limits", "limits@example.com", "Limits"));
        Cookie session = StoredSignIn.cookie(StoredSignIn.save(sessions, "google-limits"));
        cookie = session.getName() + "=" + session.getValue() + "; XSRF-TOKEN=token";
    }

    private HttpResponse<String> put(String path, String type, BodyPublisher body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", cookie)
                .header("X-XSRF-TOKEN", "token")
                .header("Content-Type", type)
                .PUT(body)
                .build();
        return http.send(request, BodyHandlers.ofString());
    }

    /** A body sent in chunks, without saying its size. */
    private static BodyPublisher chunked(String json) {
        return BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void aBodyOverTheLimitIsRefused() throws Exception {
        byte[] tooLarge = new byte[LIMIT + 1];

        assertThat(put("/api/orgs/nowhere/admin/logo", "image/png", BodyPublishers.ofByteArray(tooLarge))
                        .statusCode())
                .isEqualTo(413);
    }

    @ParameterizedTest
    @CsvSource({
        "/api/orgs/nowhere/admin/logo, image/png, 413",
        // Read by Spring's filter for forms, before any controller.
        "/api/me/identity, application/x-www-form-urlencoded, 413",
        // Stopped at the limit too, which the JSON reader reports as a body it couldn't read.
        "/api/me/identity, application/json, 400"
    })
    void aBodyThatDoesNotSayItsSizeIsCounted(String path, String type, int status) throws Exception {
        String json = "{\"riotId\": \"" + "a".repeat(LIMIT * 3) + "\"}";

        HttpResponse<String> refused = put(path, type, chunked(json));
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(status);
        assertThat(refused.body()).containsAnyOf("At most 1 MB a request", "Failed to read request");
    }

    @Test
    void aBodyWithinTheLimitGoesOn() throws Exception {
        // Not their organisation: the answer comes from the check after the body was read.
        assertThat(put("/api/orgs/nowhere/admin/logo", "image/png", BodyPublishers.ofByteArray(new byte[LIMIT]))
                        .statusCode())
                .isEqualTo(403);
        assertThat(put("/api/me/identity", "application/json", chunked("{\"riotId\": \"Éperon#EUW\"}"))
                        .statusCode())
                .isEqualTo(200);
        assertThat(accounts.requireUser("google-limits").getRiotId())
                .as("read as UTF-8")
                .isEqualTo("Éperon#EUW");
    }
}
