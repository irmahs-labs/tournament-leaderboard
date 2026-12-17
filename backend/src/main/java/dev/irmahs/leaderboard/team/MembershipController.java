package dev.irmahs.leaderboard.team;

import dev.irmahs.leaderboard.openapi.Refuses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in person's own membership of an organisation, from My account. */
@RestController
@Tag(name = "Joining and claims")
public class MembershipController {

    private final TeamService team;

    MembershipController(TeamService team) {
        this.team = team;
    }

    /** Leaves the organisation. The player record stays, unlinked. */
    @DeleteMapping("/api/orgs/{slug}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 404, when = "They aren't a member, or the organisation is unknown or suspended")
    @Refuses(status = 409, when = "The owner hands ownership on first")
    public void leave(@PathVariable String slug, @AuthenticationPrincipal OidcUser member) {
        team.leave(slug, member.getSubject());
    }
}
