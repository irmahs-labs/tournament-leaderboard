package dev.irmahs.leaderboard.organizations;

import dev.irmahs.leaderboard.openapi.Refuses;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The admin Branding screen. Admins of the organisation only; each change answers the new view. */
@RestController
@Tag(name = "Branding")
@RequestMapping("/api/orgs/{slug}/admin")
@PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
public class BrandingController {

    private final BrandingService branding;

    BrandingController(BrandingService branding) {
        this.branding = branding;
    }

    /**
     * Changes how the organisation presents itself. Everything is replaced: what's left out becomes
     * empty.
     */
    @PutMapping("/branding")
    public OrganizationView rebrand(@PathVariable String slug, @RequestBody Branding input) {
        return branding.rebrand(slug, input);
    }

    /**
     * Replaces the logo. The image is the request's body, whatever its declared type: its bytes say
     * what it is.
     */
    @PutMapping("/logo")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(
            description = "A PNG, JPEG, WebP or scriptless SVG image, 256 KB at most",
            required = true,
            content =
                    @Content(
                            mediaType = "application/octet-stream",
                            schema = @Schema(type = "string", format = "binary")))
    @Refuses(status = 413, when = "The image is over 256 KB")
    @Refuses(status = 415, when = "The image isn't a PNG, JPEG, WebP or scriptless SVG")
    public OrganizationView replaceLogo(@PathVariable String slug, @RequestBody byte[] image) {
        return branding.replaceLogo(slug, image);
    }

    /** Removes the logo: the pages go back to the initials. */
    @DeleteMapping("/logo")
    public OrganizationView removeLogo(@PathVariable String slug) {
        return branding.removeLogo(slug);
    }
}
