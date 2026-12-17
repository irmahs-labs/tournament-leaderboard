package dev.irmahs.leaderboard.founding;

import dev.irmahs.leaderboard.founding.FoundingService.Founded;
import dev.irmahs.leaderboard.founding.FoundingService.Founding;
import dev.irmahs.leaderboard.openapi.Refuses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Creating an organisation, from the home page. Signed in only. */
@RestController
@Tag(name = "Organisations")
public class FoundingController {

    private final FoundingService founding;

    FoundingController(FoundingService founding) {
        this.founding = founding;
    }

    /**
     * Creates an organisation, owned by the signed-in person. One account can own 3 at most, except
     * a platform admin.
     */
    @PostMapping("/api/orgs")
    @ResponseStatus(HttpStatus.CREATED)
    @Refuses(status = 403, when = "They already own 3 organisations, or the CSRF token is missing")
    @Refuses(status = 409, when = "The address is taken")
    public Founded found(@RequestBody Founding input, @AuthenticationPrincipal OidcUser founder) {
        return founding.found(founder.getSubject(), input);
    }
}
