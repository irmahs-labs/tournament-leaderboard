package dev.irmahs.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Addresses as they were sent, and the headers a proxy adds: only a real server shows them. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "leaderboard.rate-limits.reads=5")
@Testcontainers(disabledWithoutDocker = true)
class RequestAddressesIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @LocalServerPort
    int port;

    private final HttpClient http =
            HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), BodyHandlers.ofString());
    }

    /** Each address is read by a visitor of its own, so the counts never mix. */
    @ParameterizedTest
    @CsvSource({"/api/version, 203.0.113.1", "/%61pi/version, 203.0.113.2", "/api/%76ersion, 203.0.113.3"})
    void theReadLimitCountsAnAddressHoweverItsWritten(String path, String visitor) throws Exception {
        HttpRequest.Builder read = request(path).header("CF-Connecting-IP", visitor);
        for (int i = 0; i < 5; i++) {
            assertThat(send(read).statusCode()).isEqualTo(200);
        }
        assertThat(send(read).statusCode()).isEqualTo(429);
    }

    @Test
    void signInGoesBackToTheAddressBehindTheProxy() throws Exception {
        HttpResponse<String> start = send(request("/oauth2/authorization/google")
                .header("X-Forwarded-For", "172.70.1.1")
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Host", "leaderboard.example")
                // Headers the proxy passes on from the visitor, which the app doesn't follow.
                .header("X-Forwarded-Prefix", "/elsewhere")
                .header("Forwarded", "host=evil.example;proto=http"));

        assertThat(start.statusCode()).isEqualTo(302);
        assertThat(start.headers().firstValue("Location").orElseThrow())
                .contains("redirect_uri=https://leaderboard.example/login/oauth2/code/google");
    }
}
