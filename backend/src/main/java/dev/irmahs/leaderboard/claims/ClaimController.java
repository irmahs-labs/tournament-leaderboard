package dev.irmahs.leaderboard.claims;

import dev.irmahs.leaderboard.claims.ClaimService.ClaimRow;
import dev.irmahs.leaderboard.claims.ClaimService.ClaimState;
import dev.irmahs.leaderboard.claims.ClaimService.NewClaim;
import dev.irmahs.leaderboard.claims.ClaimService.NewProfile;
import dev.irmahs.leaderboard.claims.ClaimService.OwnDetails;
import dev.irmahs.leaderboard.claims.ClaimService.PlayerSummary;
import dev.irmahs.leaderboard.openapi.Refuses;
import dev.irmahs.leaderboard.players.PlayerAdminService.PlayerView;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Joining as a player, claiming a profile, and the admins' Claims queue. */
@RestController
@Tag(name = "Joining and claims")
public class ClaimController {

    private final ClaimService claims;

    ClaimController(ClaimService claims) {
        this.claims = claims;
    }

    /** Joins the organisation as a player. Someone already a member stays as they are. */
    @PostMapping("/api/orgs/{slug}/membership")
    public ClaimState join(@PathVariable String slug, @AuthenticationPrincipal OidcUser user) {
        return claims.join(slug, user.getSubject());
    }

    /**
     * Where the signed-in person stands here: whether they're a member, the player they're linked
     * to, and their latest claim.
     */
    @GetMapping("/api/orgs/{slug}/claim")
    public ClaimState mine(@PathVariable String slug, @AuthenticationPrincipal OidcUser user) {
        return claims.mine(slug, user.getSubject());
    }

    /** The players nobody is linked to yet, for a member to pick theirs. */
    @GetMapping("/api/orgs/{slug}/claim/players")
    @Refuses(status = 403, when = "Not a member of the organisation")
    public List<PlayerSummary> unclaimed(@PathVariable String slug, @AuthenticationPrincipal OidcUser user) {
        return claims.unclaimed(slug, user.getSubject());
    }

    /** Asks the admins to link the signed-in member to a player. */
    @PostMapping("/api/orgs/{slug}/claim")
    @Refuses(status = 403, when = "Not a member of the organisation, or the CSRF token is missing")
    @Refuses(status = 409, when = "They're already linked or have a claim waiting, or the player is already someone's")
    public ClaimState claim(
            @PathVariable String slug, @RequestBody NewClaim input, @AuthenticationPrincipal OidcUser user) {
        return claims.claim(slug, user.getSubject(), input);
    }

    /**
     * Creates the profile of a member who has never played here, with no admin needed. It takes the
     * account's Riot ID and Discord when it has them; otherwise the ones given, which become the
     * account's.
     */
    @PostMapping("/api/orgs/{slug}/players/me")
    @Refuses(status = 403, when = "Not a member of the organisation, or the CSRF token is missing")
    @Refuses(
            status = 409,
            when = "They're already linked or have a claim waiting, or another player here has the Riot ID")
    public ClaimState create(
            @PathVariable String slug, @RequestBody NewProfile input, @AuthenticationPrincipal OidcUser user) {
        return claims.create(slug, user.getSubject(), input);
    }

    /** Cancels the signed-in member's waiting claim. */
    @DeleteMapping("/api/orgs/{slug}/claim")
    @Refuses(status = 403, when = "Not a member of the organisation, or the CSRF token is missing")
    @Refuses(status = 404, when = "No claim is waiting, or the organisation is unknown or suspended")
    public ClaimState cancel(@PathVariable String slug, @AuthenticationPrincipal OidcUser user) {
        return claims.cancel(slug, user.getSubject());
    }

    /**
     * Changes the signed-in player's rank here. Their Riot ID and Discord are changed on their
     * account, for every organisation at once.
     */
    @PutMapping("/api/orgs/{slug}/claim/player")
    @Refuses(status = 403, when = "Not a member of the organisation, or the CSRF token is missing")
    @Refuses(status = 409, when = "They aren't linked to a player yet")
    public PlayerView editMine(
            @PathVariable String slug, @RequestBody OwnDetails input, @AuthenticationPrincipal OidcUser user) {
        return claims.editMine(slug, user.getSubject(), input);
    }

    /**
     * The claims in one state, oldest first.
     *
     * @param status the state to list
     */
    @GetMapping("/api/orgs/{slug}/admin/claims")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    public List<ClaimRow> queue(
            @PathVariable String slug,
            @RequestParam(defaultValue = "PENDING") ClaimStatus status,
            @AuthenticationPrincipal OidcUser admin) {
        return claims.queue(slug, admin.getSubject(), status);
    }

    /**
     * Accepts a claim: links the member to the player. The other claims waiting for the same player
     * are declined.
     *
     * @param id the claim's id
     */
    @PostMapping("/api/orgs/{slug}/admin/claims/{id}/accept")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    @Refuses(
            status = 403,
            when = "Not an admin, an admin's own claim while another admin exists, or the CSRF token is missing")
    @Refuses(
            status = 409,
            when =
                    "It was already answered, the player is already someone's, or the member left or has another profile")
    public ClaimRow accept(@PathVariable String slug, @PathVariable UUID id, @AuthenticationPrincipal OidcUser admin) {
        return claims.accept(slug, admin.getSubject(), id);
    }

    /**
     * Declines a claim, with a reason the player sees.
     *
     * @param id the claim's id
     */
    @PostMapping("/api/orgs/{slug}/admin/claims/{id}/decline")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    @Refuses(status = 409, when = "It was already answered")
    public ClaimRow decline(
            @PathVariable String slug,
            @PathVariable UUID id,
            @RequestBody Decline input,
            @AuthenticationPrincipal OidcUser admin) {
        return claims.decline(slug, admin.getSubject(), id, input.reason());
    }

    /** @param reason what the player is told, 200 characters at most; empty for none */
    public record Decline(String reason) {}
}
