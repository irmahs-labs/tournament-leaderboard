package dev.irmahs.leaderboard.team;

import dev.irmahs.leaderboard.members.MemberRole;
import dev.irmahs.leaderboard.openapi.Refuses;
import dev.irmahs.leaderboard.team.TeamService.InviteInput;
import dev.irmahs.leaderboard.team.TeamService.NewInvite;
import dev.irmahs.leaderboard.team.TeamService.TeamView;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The admin Members screen. Admins of the organisation only. */
@RestController
@Tag(name = "Members (admin)")
@RequestMapping("/api/orgs/{slug}/admin")
@PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
public class TeamController {

    private final TeamService team;

    TeamController(TeamService team) {
        this.team = team;
    }

    /** Everyone who joined, and the invites still waiting to be used. */
    @GetMapping("/members")
    public TeamView team(@PathVariable String slug) {
        return team.team(slug);
    }

    /** Makes a member an admin or a player. */
    @PutMapping("/members/{userId}/role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 409, when = "The owner is always an admin")
    public void changeRole(@PathVariable String slug, @PathVariable UUID userId, @RequestBody RoleInput input) {
        team.changeRole(slug, userId, input.role());
    }

    /** Removes a member. Their account and their player stay, scores included. */
    @DeleteMapping("/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 409, when = "The owner can't be removed")
    public void remove(@PathVariable String slug, @PathVariable UUID userId) {
        team.remove(slug, userId);
    }

    /**
     * Hands ownership to another admin; the former owner stays an admin. Only the owner or a platform admin can.
     */
    @PostMapping("/members/{userId}/ownership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 403, when = "Neither the owner nor a platform admin, or the CSRF token is missing")
    @Refuses(status = 409, when = "The new owner isn't an admin yet")
    public void transferOwnership(
            @PathVariable String slug, @PathVariable UUID userId, @AuthenticationPrincipal OidcUser owner) {
        team.transferOwnership(slug, owner.getSubject(), userId);
    }

    /**
     * Invites someone to be an admin, by the email of their Google account. The code is shown only
     * in this answer.
     */
    @PostMapping("/invites")
    @ResponseStatus(HttpStatus.CREATED)
    @Refuses(status = 409, when = "That account is already an admin")
    public NewInvite invite(
            @PathVariable String slug, @RequestBody InviteInput input, @AuthenticationPrincipal OidcUser admin) {
        return team.invite(slug, admin.getSubject(), input);
    }

    /**
     * Stops an invite working. Revoking it again changes nothing.
     *
     * @param id the invite's id
     */
    @DeleteMapping("/invites/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable String slug, @PathVariable UUID id) {
        team.revoke(slug, id);
    }

    public record RoleInput(MemberRole role) {}
}
