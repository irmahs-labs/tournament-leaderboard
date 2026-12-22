package dev.irmahs.leaderboard.platform;

import dev.irmahs.leaderboard.openapi.Refuses;
import dev.irmahs.leaderboard.organizations.OrganizationStatus;
import dev.irmahs.leaderboard.platform.PlatformService.PlatformOrganization;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The platform admin's Organisations screen. */
@RestController
@Tag(name = "Platform")
@RequestMapping("/api/platform/organizations")
public class PlatformController {

    private final PlatformService platform;

    PlatformController(PlatformService platform) {
        this.platform = platform;
    }

    /** Every organisation, with its owner, members and activity. For platform admins. */
    @GetMapping
    @Refuses(status = 403, when = "Platform admins only")
    public List<PlatformOrganization> organizations(@AuthenticationPrincipal OidcUser admin) {
        return platform.organizations(admin.getSubject());
    }

    /** Suspends or reactivates an organisation. For platform admins. */
    @PutMapping("/{slug}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 403, when = "Platform admins only, or the CSRF token is missing")
    @Refuses(status = 404, when = "No such organisation")
    public void changeStatus(
            @PathVariable String slug,
            @RequestBody OrganizationStatusInput input,
            @AuthenticationPrincipal OidcUser admin) {
        platform.changeStatus(admin.getSubject(), slug, input.status());
    }

    /** Puts an organisation on the home page, in place of the one there. For platform admins. */
    @PutMapping("/{slug}/featured")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 403, when = "Platform admins only, or the CSRF token is missing")
    @Refuses(status = 404, when = "No such organisation")
    @Refuses(status = 409, when = "The organisation is suspended")
    public void feature(@PathVariable String slug, @AuthenticationPrincipal OidcUser admin) {
        platform.feature(admin.getSubject(), slug);
    }

    /**
     * Deletes an organisation with its seasons, games, players and members, once its name is typed.
     * For platform admins. This can't be undone.
     */
    @DeleteMapping("/{slug}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 403, when = "Platform admins only, or the CSRF token is missing")
    @Refuses(status = 404, when = "No such organisation")
    @Refuses(status = 409, when = "It has games or other admins, and `notEmpty` isn't true")
    public void delete(
            @PathVariable String slug, @RequestBody DeleteInput input, @AuthenticationPrincipal OidcUser admin) {
        platform.delete(admin.getSubject(), slug, input.name(), Boolean.TRUE.equals(input.notEmpty()));
    }

    /**
     * Deletes a player who never played. For platform admins.
     *
     * @param id the player's id
     */
    @DeleteMapping("/{slug}/players/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 403, when = "Platform admins only, or the CSRF token is missing")
    @Refuses(status = 404, when = "No such organisation or player")
    @Refuses(status = 409, when = "The player has played: their results stay")
    public void deletePlayer(
            @PathVariable String slug, @PathVariable UUID id, @AuthenticationPrincipal OidcUser admin) {
        platform.deletePlayer(admin.getSubject(), slug, id);
    }

    /**
     * @param name the organisation's name, typed to confirm
     * @param notEmpty true once the platform admin confirmed deleting one with games or other admins
     */
    public record DeleteInput(String name, Boolean notEmpty) {}

    public record OrganizationStatusInput(OrganizationStatus status) {}
}
