package dev.irmahs.leaderboard.players;

import dev.irmahs.leaderboard.openapi.Refuses;
import dev.irmahs.leaderboard.players.PlayerAdminService.PlayerInput;
import dev.irmahs.leaderboard.players.PlayerAdminService.PlayerView;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The admin Players screen. Admins of the organisation only. */
@RestController
@Tag(name = "Players (admin)")
@RequestMapping("/api/orgs/{slug}/admin/players")
@PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
public class PlayerAdminController {

    private final PlayerAdminService players;

    PlayerAdminController(PlayerAdminService players) {
        this.players = players;
    }

    /**
     * The organisation's players, with the details only admins see.
     *
     * @param q part of a Riot ID or another name; everyone when left out
     */
    @GetMapping
    public List<PlayerView> search(@PathVariable String slug, @RequestParam(required = false) String q) {
        return players.search(slug, q);
    }

    /** Adds a player. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Refuses(status = 403, when = "The Google email is the admin's own, while another admin exists")
    @Refuses(status = 409, when = "The Riot ID is taken, or another player already waits for the Google email")
    public PlayerView add(
            @PathVariable String slug, @AuthenticationPrincipal OidcUser user, @RequestBody PlayerInput input) {
        return players.add(slug, user.getSubject(), input);
    }

    /**
     * Changes a player's details. A new Riot ID keeps the old one as an alias.
     *
     * @param id the player's id
     */
    @PutMapping("/{id}")
    @Refuses(status = 403, when = "The Google email is the admin's own, while another admin exists")
    @Refuses(
            status = 409,
            when =
                    "The Riot ID is taken, another player already waits for the Google email, or the player is linked to an account, which keeps its own Riot ID and Discord")
    public PlayerView edit(
            @PathVariable String slug,
            @AuthenticationPrincipal OidcUser user,
            @PathVariable UUID id,
            @RequestBody PlayerInput input) {
        return players.edit(slug, user.getSubject(), id, input);
    }
}
