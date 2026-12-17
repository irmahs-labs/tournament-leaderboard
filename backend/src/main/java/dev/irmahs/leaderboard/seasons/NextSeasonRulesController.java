package dev.irmahs.leaderboard.seasons;

import dev.irmahs.leaderboard.organizations.OrganizationService;
import dev.irmahs.leaderboard.seasons.SeasonService.RulesView;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The rules saved for the next season: shown, and offered when a season starts. Admins only. */
@RestController
@Tag(name = "Scoring rules (admin)")
@RequestMapping("/api/orgs/{slug}/admin/next-season-rules")
@PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
public class NextSeasonRulesController {

    private final OrganizationService organizations;
    private final NextSeasonRules nextSeason;

    NextSeasonRulesController(OrganizationService organizations, NextSeasonRules nextSeason) {
        this.organizations = organizations;
        this.nextSeason = nextSeason;
    }

    /** The rules saved for the next season. */
    @GetMapping
    @ApiResponse(responseCode = "200", description = "The rules")
    @ApiResponse(responseCode = "204", description = "None are saved", content = @Content)
    public ResponseEntity<RulesView> rules(@PathVariable String slug) {
        UUID organizationId = organizations.requireActive(slug).getId();
        return nextSeason
                .load(organizationId)
                .map(SeasonService::rulesOf)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Forgets the rules saved for the next season. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discard(@PathVariable String slug) {
        nextSeason.clear(organizations.requireActive(slug).getId());
    }
}
