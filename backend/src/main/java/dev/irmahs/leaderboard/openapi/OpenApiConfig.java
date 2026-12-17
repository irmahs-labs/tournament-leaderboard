package dev.irmahs.leaderboard.openapi;

import io.swagger.v3.core.util.PrimitiveType;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.springdoc.core.customizers.GlobalOperationCustomizer;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.method.HandlerMethod;

/**
 * The API described in OpenAPI, at {@code /api/openapi} and {@code /api/openapi.yaml}. Addresses,
 * parameters and shapes come from the controllers, and their descriptions from the controllers' and
 * records' Javadoc. What every endpoint shares is added here: who may call it, the errors any of
 * them can answer, and the parameters most of them take.
 */
@Configuration
class OpenApiConfig {

    static final String SESSION = "session";
    static final String CSRF = "csrf";
    private static final String PROBLEM = "Problem";

    /** Parameters that mean the same wherever they are. A controller's own description wins. */
    private static final Map<String, String> SHARED_PARAMETERS = Map.of(
            "slug", "The organisation's address, such as `alsace-arena`",
            "season", "The season's number, from 1",
            "number", "The season's number, from 1",
            "game", "The game's number in the match, from 1",
            "player", "The player's id",
            "userId", "The member's account id, from the list of members");

    /** Every tag the controllers use, in reading order. */
    private static final List<Tag> TAGS = List.of(
            tag("Organisations", "An organisation's public details, and creating one"),
            tag("Seasons", "An organisation's seasons and how their points are counted"),
            tag("Results", "Standings, matches and players' seasons"),
            tag("Players", "The players of an organisation"),
            tag("Ranks", "The Valorant ranks"),
            tag("Account", "The signed-in person"),
            tag("Notices", "What the signed-in person is told about"),
            tag("Joining and claims", "Joining an organisation, and being linked to one of its players"),
            tag("Invites", "Codes that make someone an admin"),
            tag("Schedule and rosters", "Planning matches, and who plays in them"),
            tag("Scores (admin)", "Entering a game's scores"),
            tag("Seasons (admin)", "Starting, changing and closing seasons"),
            tag("Scoring rules (admin)", "What stats, wins and bonuses are worth"),
            tag("Players (admin)", "The players, with what only admins see"),
            tag("Members (admin)", "Members, their roles, and invites"),
            tag("Branding", "How an organisation presents itself, for its admins"),
            tag("Bug reports", "Sending one, and the platform admins' list"),
            tag("Platform", "Every organisation, for platform admins"),
            tag("App", "The running app"));

    private static final Pattern LINK = Pattern.compile("\\{@link \\S+ ([^}]+)}");

    private static final String ABOUT = """
            Results, standings, schedules and scoring of community Valorant tournaments.

            **Reading results needs no sign-in.** Everything else needs a session: people sign in with Google, \
            in a browser, from `/oauth2/authorization/google`, which sets the `JSESSIONID` cookie. There are no \
            API keys.

            **Changes need a CSRF token** (every `POST`, `PUT` and `DELETE`): send the value of the `XSRF-TOKEN` \
            cookie, which any answer sets, back in the `X-XSRF-TOKEN` header. Without it the answer is 403.

            **Empty values** are sent as `null`, never left out. A description saying "nothing" means `null`.

            **Errors** are JSON problem details (RFC 9457), whose `detail` can be shown to people. A 401, and a \
            403 refused before reaching the endpoint, may come without one.

            **Limits**, per address and minute: 1,200 reads and 120 changes. Beyond, the answer is 429 with \
            `Retry-After`.
            """;

    @Bean
    OpenAPI api(Optional<BuildProperties> build) {
        // Times of day, such as a match's start, as the API writes them: 20:30:00.
        PrimitiveType.enablePartialTime();
        return new OpenAPI()
                .info(new Info()
                        .title("Tournament Leaderboard")
                        .version(build.map(BuildProperties::getVersion).orElse("unknown"))
                        .description(ABOUT)
                        .license(new License()
                                .name("MIT")
                                .url("https://github.com/irmahs-labs/tournament-leaderboard/blob/main/LICENSE")))
                .tags(TAGS)
                // Relative, so the description is right wherever it's read from.
                .servers(List.of(new Server().url("/")))
                .components(new Components()
                        .addSecuritySchemes(
                                SESSION,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.COOKIE)
                                        .name("JSESSIONID")
                                        .description("The session Google sign-in opens"))
                        .addSecuritySchemes(
                                CSRF,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .name("X-XSRF-TOKEN")
                                        .description("The XSRF-TOKEN cookie's value")));
    }

    /** Signing out is Spring Security's, not a controller's. */
    @Bean
    OpenApiCustomizer sharedParts() {
        return api -> {
            api.getComponents().getSchemas().values().forEach(OpenApiConfig::tidy);
            api.getComponents().addSchemas(PROBLEM, problem());
            Operation logout = new Operation()
                    .operationId("logout")
                    .addTagsItem("Account")
                    .summary("Signs out of this browser.")
                    .security(List.of(new SecurityRequirement().addList(CSRF)))
                    .responses(new ApiResponses()
                            .addApiResponse("204", new ApiResponse().description("Signed out, or already was")));
            addRefusals(logout, Set.of("403", "429"));
            api.path("/api/logout", new PathItem().post(logout));
        };
    }

    @Bean
    GlobalOperationCustomizer whatEveryEndpointShares() {
        return (operation, handler) -> {
            boolean admin = isAdminOnly(handler);
            boolean signedIn = admin || takesTheSignedInPerson(handler);
            boolean change = !handler.hasMethodAnnotation(GetMapping.class);
            List<Parameter> parameters = operation.getParameters() == null ? List.of() : operation.getParameters();

            operation.setOperationId(idOf(handler));
            operation.setSummary(tidy(operation.getSummary()));
            operation.setDescription(afterSummary(operation, admin));
            parameters.forEach(OpenApiConfig::describe);
            if (operation.getRequestBody() != null) {
                operation
                        .getRequestBody()
                        .setDescription(tidy(operation.getRequestBody().getDescription()));
            }
            operation.getResponses().values().forEach(answer -> answer.setDescription(tidy(answer.getDescription())));
            if (signedIn) {
                SecurityRequirement needs = new SecurityRequirement().addList(SESSION);
                operation.setSecurity(List.of(change ? needs.addList(CSRF) : needs));
            }
            AnnotatedElementUtils.findMergedRepeatableAnnotations(handler.getMethod(), Refuses.class)
                    .forEach(refusal -> operation
                            .getResponses()
                            .addApiResponse(
                                    String.valueOf(refusal.status()), new ApiResponse().description(refusal.when())));
            addRefusals(operation, refusalsOf(operation, parameters, admin, signedIn, change));
            return operation;
        };
    }

    private static boolean isAdminOnly(HandlerMethod handler) {
        return handler.hasMethodAnnotation(PreAuthorize.class)
                || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), PreAuthorize.class);
    }

    private static boolean takesTheSignedInPerson(HandlerMethod handler) {
        return Arrays.stream(handler.getMethodParameters())
                .anyMatch(parameter -> parameter.hasParameterAnnotation(AuthenticationPrincipal.class));
    }

    /** The rest of the Javadoc: springdoc repeats its first sentence, already the summary. */
    private static String afterSummary(Operation operation, boolean admin) {
        String text = Objects.requireNonNullElse(tidy(operation.getDescription()), "");
        String summary = Objects.requireNonNullElse(operation.getSummary(), "");
        String rest =
                text.startsWith(summary) ? text.substring(summary.length()).strip() : text;
        String whole = admin ? (rest + " For the organisation's admins and platform admins.").strip() : rest;
        return whole.isEmpty() ? null : whole;
    }

    /** Javadoc as plain sentences: on one line, code in backticks, links as their text, a capital first. */
    private static String tidy(String javadoc) {
        if (javadoc == null) {
            return null;
        }
        String text = LINK.matcher(javadoc)
                .replaceAll("$1")
                .replace("<code>", "`")
                .replace("</code>", "`")
                .replaceAll("\\s+", " ")
                .strip();
        return StringUtils.capitalize(text);
    }

    private static void tidy(Schema<?> schema) {
        schema.setDescription(tidy(schema.getDescription()));
        if (schema.getProperties() != null) {
            schema.getProperties().values().forEach(OpenApiConfig::tidy);
        }
    }

    private static Tag tag(String name, String description) {
        return new Tag().name(name).description(description);
    }

    /** The controller and method, such as {@code claimAccept}: unique, and it doesn't move when others come. */
    private static String idOf(HandlerMethod handler) {
        String controller = handler.getBeanType().getSimpleName().replace("Controller", "");
        String method = handler.getMethod().getName();
        return controller.equalsIgnoreCase(method)
                ? method
                : StringUtils.uncapitalize(controller) + StringUtils.capitalize(method);
    }

    private static void describe(Parameter parameter) {
        if (!StringUtils.hasText(parameter.getDescription())) {
            parameter.setDescription(SHARED_PARAMETERS.get(parameter.getName()));
        }
        parameter.setDescription(tidy(parameter.getDescription()));
    }

    /** The refusals that follow from what an endpoint takes and who it's for. */
    private static Set<String> refusalsOf(
            Operation operation, List<Parameter> parameters, boolean admin, boolean signedIn, boolean change) {
        Set<String> codes = new TreeSet<>(Set.of("429"));
        if (operation.getRequestBody() != null
                || parameters.stream().anyMatch(parameter -> !isFreeText(parameter.getSchema()))) {
            codes.add("400");
        }
        if (signedIn) {
            codes.add("401");
        }
        if (admin || change) {
            codes.add("403");
        }
        if (parameters.stream().anyMatch(parameter -> "path".equals(parameter.getIn()))) {
            codes.add("404");
        }
        return codes;
    }

    private static boolean isFreeText(Schema<?> schema) {
        return schema != null
                && schema.getFormat() == null
                && schema.getEnum() == null
                && ("string".equals(schema.getType())
                        || schema.getTypes() != null && schema.getTypes().contains("string"));
    }

    /** Adds these refusals, keeping the ones the controller describes itself; all answer a problem. */
    private static void addRefusals(Operation operation, Set<String> codes) {
        ApiResponses responses = operation.getResponses();
        codes.forEach(code -> {
            if (!responses.containsKey(code)) {
                responses.addApiResponse(code, new ApiResponse().description(meaningOf(code)));
            }
        });
        responses.forEach((code, response) -> {
            if (code.startsWith("4") || code.startsWith("5")) {
                response.setContent(new Content()
                        .addMediaType(
                                "application/problem+json", new MediaType().schema(new Schema<>().$ref(PROBLEM))));
            }
            if ("429".equals(code)) {
                response.addHeaderObject(
                        "Retry-After",
                        new Header()
                                .description("Seconds to wait, when the limit is per minute")
                                .schema(new IntegerSchema()));
            }
        });
    }

    private static String meaningOf(String code) {
        return switch (code) {
            case "400" -> "Something in the request is wrong: `detail` says what";
            case "401" -> "Not signed in";
            case "403" -> "Not allowed, or the CSRF token is missing";
            case "404" -> "The organisation is unknown or suspended, or what's asked for doesn't exist";
            case "429" -> "Too many requests from this address: wait a minute";
            default -> throw new IllegalArgumentException(String.format(Locale.ROOT, "No meaning for %s", code));
        };
    }

    private static Schema<?> problem() {
        return new ObjectSchema()
                .description("What went wrong (RFC 9457)")
                .addProperty("status", new IntegerSchema().description("The HTTP status"))
                .addProperty("title", new StringSchema().description("The status in words"))
                .addProperty("detail", new StringSchema().description("What went wrong, in English"))
                .addProperty("instance", new StringSchema().description("The address called"));
    }
}
