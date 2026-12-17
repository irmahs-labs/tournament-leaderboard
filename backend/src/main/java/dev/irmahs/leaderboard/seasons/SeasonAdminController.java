package dev.irmahs.leaderboard.seasons;

import dev.irmahs.leaderboard.openapi.Refuses;
import dev.irmahs.leaderboard.seasons.SeasonAdminService.NewSeason;
import dev.irmahs.leaderboard.seasons.SeasonAdminService.SeasonInput;
import dev.irmahs.leaderboard.seasons.SeasonService.SeasonView;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The admin Seasons screen. Admins of the organisation only. */
@RestController
@Tag(name = "Seasons (admin)")
@RequestMapping("/api/orgs/{slug}/admin/seasons")
@PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
public class SeasonAdminController {

    private final SeasonAdminService seasons;

    SeasonAdminController(SeasonAdminService seasons) {
        this.seasons = seasons;
    }

    /**
     * Starts the next season, numbered after the latest. It takes the rules saved for it, another
     * season's, or the platform defaults.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Refuses(status = 404, when = "The organisation is unknown or suspended, or the season to copy doesn't exist")
    @Refuses(status = 409, when = "No rules are saved for the next season")
    public SeasonView start(@PathVariable String slug, @RequestBody NewSeason input) {
        return seasons.start(slug, input);
    }

    /** Changes a season's name, dates and shape, and closes or reopens it. */
    @PutMapping("/{number}")
    @Refuses(status = 409, when = "A saved game wouldn't fit any more")
    public SeasonView edit(@PathVariable String slug, @PathVariable int number, @RequestBody SeasonInput input) {
        return seasons.edit(slug, number, input);
    }
}
