package dev.irmahs.leaderboard.presence;

import dev.irmahs.leaderboard.openapi.Refuses;
import dev.irmahs.leaderboard.security.ClientAddress;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** The count of open pages shown in every header, as a stream of server-sent events. */
@RestController
@Tag(name = "App")
class OnlineController {

    /** Long enough to cost nothing, short enough that no stream is held forever. */
    static final Duration STREAM_LIFETIME = Duration.ofMinutes(30);

    private final OnlineCount online;

    OnlineController(OnlineCount online) {
        this.online = online;
    }

    /**
     * The number of open pages, as a stream of server-sent events. Each change sends an event named
     * `online` whose data is the number.
     */
    @GetMapping(path = "/api/online", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ApiResponse(
            responseCode = "200",
            description = "The stream, closed after 30 minutes: connect again",
            content = @Content(mediaType = "text/event-stream", schema = @Schema(type = "string")))
    @Refuses(status = 429, when = "Too many open pages from this address, or too many requests")
    @Refuses(status = 503, when = "Too many open pages")
    SseEmitter online(HttpServletRequest request) {
        return online.join(ClientAddress.of(request), STREAM_LIFETIME.toMillis());
    }
}
