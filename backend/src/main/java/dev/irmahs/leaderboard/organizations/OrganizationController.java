package dev.irmahs.leaderboard.organizations;

import dev.irmahs.leaderboard.openapi.Refuses;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** What every page of an organisation needs first, and its logo. */
@RestController
@Tag(name = "Organisations")
public class OrganizationController {

    /** An SVG opened on its own can't run anything or load anything. */
    static final String LOGO_POLICY = "default-src 'none'; style-src 'unsafe-inline'; sandbox";

    private final BrandingService branding;

    OrganizationController(BrandingService branding) {
        this.branding = branding;
    }

    /** An organisation's names, language, accent colour, links and logo. */
    @GetMapping("/api/orgs/{slug}")
    public OrganizationView organization(@PathVariable String slug) {
        return branding.view(slug);
    }

    /** The organisation a platform admin chose as the home page's example. */
    @GetMapping("/api/featured")
    @ApiResponse(responseCode = "200", description = "The organisation")
    @ApiResponse(
            responseCode = "204",
            description = "No organisation is featured, or it's suspended",
            content = @Content)
    public ResponseEntity<OrganizationView> featured() {
        return branding.featured()
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** An organisation's logo. Its address changes with the logo, so browsers can keep it for a year. */
    @GetMapping("/api/orgs/{slug}/logo")
    @ApiResponse(
            responseCode = "200",
            description = "The image",
            content = {
                @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary")),
                @Content(mediaType = "image/jpeg", schema = @Schema(type = "string", format = "binary")),
                @Content(mediaType = "image/webp", schema = @Schema(type = "string", format = "binary")),
                @Content(mediaType = "image/svg+xml", schema = @Schema(type = "string", format = "binary"))
            })
    @Refuses(status = 404, when = "The organisation has no logo, or is unknown or suspended")
    public ResponseEntity<byte[]> logo(@PathVariable String slug) {
        return branding.logo(slug)
                .map(logo -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(logo.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic())
                        .lastModified(logo.updatedAt())
                        .header("Content-Security-Policy", LOGO_POLICY)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .body(logo.bytes()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
