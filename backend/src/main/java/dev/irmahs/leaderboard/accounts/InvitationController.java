package dev.irmahs.leaderboard.accounts;

import dev.irmahs.leaderboard.openapi.Refuses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Answering the player profiles that wait for the signed-in person's Google email; GET /api/me lists them. */
@RestController
@RequestMapping("/api/me/invitations")
@Tag(name = "Account")
public class InvitationController {

    private final InvitationService invitations;

    InvitationController(InvitationService invitations) {
        this.invitations = invitations;
    }

    /** Takes the profile: joins its organisation as a player if needed, linked to it. */
    @PostMapping("/{player}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 404, when = "No such invitation waits for them")
    public void accept(@AuthenticationPrincipal OidcUser user, @PathVariable UUID player) {
        invitations.accept(user.getSubject(), player);
    }

    /** Refuses the profile, which no longer waits for their email. */
    @DeleteMapping("/{player}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 404, when = "No such invitation waits for them")
    public void decline(@AuthenticationPrincipal OidcUser user, @PathVariable UUID player) {
        invitations.decline(user.getSubject(), player);
    }
}
