package dev.irmahs.leaderboard.team;

import dev.irmahs.leaderboard.members.Membership;
import dev.irmahs.leaderboard.openapi.Refuses;
import dev.irmahs.leaderboard.security.ClientAddress;
import dev.irmahs.leaderboard.team.JoinService.JoinView;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The join page: anyone can see what a code is for; using it needs a signed-in account. Lookups
 * are limited per address (the visitor's, from Cloudflare), so guessing codes is pointless.
 */
@RestController
@Tag(name = "Invites")
public class JoinController {

    private final JoinService join;
    private final CodeLookupLimit limit;

    JoinController(JoinService join, CodeLookupLimit limit) {
        this.join = join;
        this.limit = limit;
    }

    /**
     * What an invite is for, and whether it can still be used. 10 lookups a minute per address.
     *
     * @param code the code, such as {@code K7QM-4FXP}
     */
    @GetMapping("/api/invites/{code}")
    @Refuses(status = 404, when = "There's no such code, or its organisation is gone or suspended")
    public JoinView look(@PathVariable String code, HttpServletRequest request) {
        checkLimit(request);
        return join.look(code);
    }

    /**
     * Uses an invite for the signed-in account. Someone already an admin stays one.
     *
     * @param code the code, such as {@code K7QM-4FXP}
     */
    @PostMapping("/api/invites/{code}/accept")
    @Refuses(status = 403, when = "The invite is for another Google account, or the CSRF token is missing")
    @Refuses(status = 404, when = "There's no such code, or its organisation is gone or suspended")
    @Refuses(status = 410, when = "The invite expired, was used or was revoked: `detail` is its state")
    public Membership accept(
            @PathVariable String code, @AuthenticationPrincipal OidcUser user, HttpServletRequest request) {
        checkLimit(request);
        return join.accept(code, user.getSubject());
    }

    private void checkLimit(HttpServletRequest request) {
        if (!limit.allow(ClientAddress.of(request))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many tries: wait a minute");
        }
    }
}
