package dev.irmahs.leaderboard.stats;

import dev.irmahs.leaderboard.openapi.Refuses;
import dev.irmahs.leaderboard.seasons.SeasonService.RulesView;
import dev.irmahs.leaderboard.stats.RulesAdminService.NewBonusInput;
import dev.irmahs.leaderboard.stats.RulesAdminService.RulesInput;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The admin Scoring screen: a season's rules. Admins of the organisation only. */
@RestController
@Tag(name = "Scoring rules (admin)")
@RequestMapping("/api/orgs/{slug}/admin/seasons/{number}/rules")
@PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
public class RulesAdminController {

    private final RulesAdminService rules;

    RulesAdminController(RulesAdminService rules) {
        this.rules = rules;
    }

    /**
     * Changes a season's scoring rules, or keeps them for the next season. What the request leaves
     * out stays as it is.
     *
     * @param apply {@code current} changes the season and works out its games again; {@code next}
     *     keeps the rules for the organisation's next season and leaves this one as it is
     */
    @PutMapping
    @Refuses(status = 409, when = "The season is finished")
    public RulesView save(
            @PathVariable String slug,
            @PathVariable int number,
            @RequestParam(defaultValue = "current") String apply,
            @RequestBody RulesInput input) {
        return switch (apply) {
            case "current" -> rules.save(slug, number, input);
            case "next" -> rules.saveForNextSeason(slug, number, input);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "apply is current or next");
        };
    }

    /** Adds a bonus of the admins' own, and works out who won it in every saved game. */
    @PostMapping("/bonuses")
    @ResponseStatus(HttpStatus.CREATED)
    @Refuses(status = 409, when = "The season is finished")
    public RulesView addBonus(@PathVariable String slug, @PathVariable int number, @RequestBody NewBonusInput input) {
        return rules.addBonus(slug, number, input);
    }

    /**
     * Removes a bonus, with every award of it in the season's games.
     *
     * @param code the bonus's code, such as {@code MVP}
     */
    @DeleteMapping("/bonuses/{code}")
    @Refuses(status = 409, when = "The season is finished")
    public RulesView removeBonus(@PathVariable String slug, @PathVariable int number, @PathVariable String code) {
        return rules.removeBonus(slug, number, code);
    }

    /** Gives the season the platform's rules, keeping its other bonuses. */
    @PostMapping("/platform-defaults")
    @Refuses(status = 409, when = "The season is finished")
    public RulesView usePlatformDefaults(@PathVariable String slug, @PathVariable int number) {
        return rules.usePlatformDefaults(slug, number);
    }
}
