package dev.irmahs.leaderboard.accounts;

import dev.irmahs.leaderboard.accounts.AccountService.Me;
import dev.irmahs.leaderboard.accounts.IdentityService.IdentityInput;
import dev.irmahs.leaderboard.openapi.Refuses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Who is signed in, and which organisations they belong to. */
@RestController
@Tag(name = "Account")
public class MeController {

    private final AccountService accounts;
    private final IdentityService identity;
    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    MeController(
            AccountService accounts,
            IdentityService identity,
            FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.accounts = accounts;
        this.identity = identity;
        this.sessions = sessions;
    }

    /** The signed-in person: their account and their organisations. */
    @GetMapping("/api/me")
    public Me me(@AuthenticationPrincipal OidcUser user) {
        return accounts.me(user.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again"));
    }

    /**
     * Changes the Riot ID and Discord username shown on every profile linked to the account. A new
     * Riot ID keeps the old one as an alias at each organisation.
     */
    @PutMapping("/api/me/identity")
    @Refuses(status = 409, when = "Another player of one of their organisations has the Riot ID")
    public Me changeIdentity(@AuthenticationPrincipal OidcUser user, @RequestBody IdentityInput input) {
        identity.change(user.getSubject(), input);
        return me(user);
    }

    /**
     * Deletes the signed-in person's account, then signs them out everywhere. Their sessions on
     * other devices hold their email and name too, so they go as well.
     */
    @DeleteMapping("/api/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 409, when = "They own an organisation: its ownership is handed on first")
    public void delete(@AuthenticationPrincipal OidcUser user, HttpServletRequest request) throws ServletException {
        accounts.delete(user.getSubject());
        request.logout();
        sessions.findByPrincipalName(user.getName()).keySet().forEach(sessions::deleteById);
    }
}
