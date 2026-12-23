package dev.irmahs.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The API's OpenAPI description: complete, and right about who may call what. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class OpenApiIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    RequestMappingHandlerMapping requestMappingHandlerMapping;

    JsonNode api;

    record Endpoint(HttpMethod method, String path, JsonNode description) {

        @Override
        public String toString() {
            return method + " " + path;
        }
    }

    @BeforeEach
    void read() throws Exception {
        api = JsonMapper.shared()
                .readTree(mvc.get().uri("/api/openapi").exchange().getResponse().getContentAsString());
    }

    @Test
    void isPublicAsJsonAndYaml() {
        assertThat(mvc.get().uri("/api/openapi"))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        assertThat(mvc.get().uri("/api/openapi.yaml")).hasStatusOk().bodyText().startsWith("openapi: 3.1");
        assertThat(api.at("/servers/0/url").asString()).isEqualTo("/");
    }

    /** Counts how often the description is built, which is slow. */
    @TestConfiguration
    static class Builds {

        static final AtomicInteger COUNT = new AtomicInteger();

        @Bean
        OpenApiCustomizer countBuilds() {
            return description -> COUNT.incrementAndGet();
        }
    }

    @Test
    void isBuiltOnceWhateverLanguageIsAskedFor() {
        int before = Builds.COUNT.get();

        for (String language : List.of("fr", "de-CH", "ja, en;q=0.5", "zz-ZZ", "en-GB")) {
            assertThat(mvc.get().uri("/api/openapi").header("Accept-Language", language))
                    .hasStatusOk();
        }

        assertThat(before).as("built for the first request").isPositive();
        assertThat(Builds.COUNT.get()).isEqualTo(before);
    }

    @Test
    void holdsEveryEndpointAndNothingElse() {
        Set<String> served = new TreeSet<>(Set.of("POST /api/logout"));
        requestMappingHandlerMapping.getHandlerMethods().forEach((mapping, handler) -> {
            for (String path : mapping.getPatternValues()) {
                if (path.startsWith("/api/") && !path.startsWith("/api/openapi")) {
                    mapping.getMethodsCondition().getMethods().forEach(method -> served.add(method + " " + path));
                }
            }
        });

        assertThat(endpoints().map(Endpoint::toString)).containsExactlyInAnyOrderElementsOf(served);
    }

    @Test
    void describesEveryEndpointAndParameter() {
        SoftAssertions softly = new SoftAssertions();
        endpoints().forEach(endpoint -> {
            softly.assertThat(endpoint.description().path("summary").asString(""))
                    .as("summary of %s", endpoint)
                    .isNotBlank();
            endpoint.description()
                    .path("parameters")
                    .forEach(parameter -> softly.assertThat(
                                    parameter.path("description").asString(""))
                            .as("%s of %s", parameter.path("name"), endpoint)
                            .isNotBlank());
        });
        softly.assertAll();
        assertThat(endpoints()
                        .map(endpoint ->
                                endpoint.description().path("operationId").asString()))
                .doesNotHaveDuplicates();
    }

    @Test
    void saysWhatEveryEndpointAnswers() {
        assertThat(endpoints())
                .allSatisfy(endpoint -> assertThat(
                                endpoint.description().path("responses").propertyNames())
                        .as("answers of %s", endpoint)
                        .anyMatch(code -> code.startsWith("2"))
                        .contains("429"));
        JsonNode answers =
                api.path("paths").path("/api/orgs/{slug}/claim").path("post").path("responses");
        assertThat(answers.at("/200/content/application~1json/schema/$ref").asString())
                .isEqualTo("#/components/schemas/ClaimState");
        assertThat(answers.at("/409/description").asString()).contains("claim waiting");
    }

    @Test
    void describesEveryTag() {
        List<String> described = api.path("tags")
                .valueStream()
                .map(tag -> tag.path("name").asString())
                .toList();

        assertThat(endpoints()
                        .flatMap(endpoint -> endpoint.description().path("tags").valueStream())
                        .map(JsonNode::asString))
                .isSubsetOf(described);
    }

    @Test
    void leavesNoJavadocMarkupInTheText() {
        assertThat(api.toString()).doesNotContain("{@", "<code>", "\\n  ");
    }

    @Test
    void saysWhichEndpointsNeedSigningIn() {
        SoftAssertions softly = new SoftAssertions();
        endpoints().forEach(endpoint -> {
            boolean needsSession =
                    endpoint.description().path("security").toString().contains("\"session\"");
            String address = endpoint.path()
                    .replace("{slug}", "nowhere")
                    .replaceAll("\\{(id|player|userId)}", "00000000-0000-0000-0000-000000000000")
                    .replaceAll("\\{\\w+}", "1");
            int status = mvc.method(endpoint.method())
                    .uri(address)
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}")
                    // Doesn't wait for /api/online, a stream that stays open.
                    .asyncExchange()
                    .getResponse()
                    .getStatus();
            softly.assertThat(status == 401).as("%s needs signing in", endpoint).isEqualTo(needsSession);
        });
        softly.assertAll();
    }

    @Test
    void neverMixesUpTwoShapesOfTheSameName() {
        // Schemas go by the record's simple name: two records of one name would silently become one.
        assertThat(propertiesOf("AnswerStatusInput")).containsExactly("status");
        assertThat(api.at("/components/schemas/AnswerStatusInput/properties/status/enum")
                        .valueStream()
                        .map(JsonNode::asString))
                .containsExactly("CONFIRMED", "WAITING", "DECLINED");
        assertThat(api.at("/components/schemas/OrganizationStatusInput/properties/status/enum")
                        .valueStream()
                        .map(JsonNode::asString))
                .containsExactly("ACTIVE", "SUSPENDED");
    }

    private List<String> propertiesOf(String schema) {
        return List.copyOf(
                api.at("/components/schemas/" + schema + "/properties").propertyNames());
    }

    private Stream<Endpoint> endpoints() {
        return api.path("paths").properties().stream()
                .flatMap(path -> path.getValue().properties().stream()
                        .map(method -> new Endpoint(
                                HttpMethod.valueOf(method.getKey().toUpperCase(Locale.ROOT)),
                                path.getKey(),
                                method.getValue())));
    }
}
