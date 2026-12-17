package dev.irmahs.leaderboard.stats;

import dev.irmahs.leaderboard.stats.SeasonResultsService.LeaderboardView;
import dev.irmahs.leaderboard.stats.SeasonResultsService.MatchCard;
import dev.irmahs.leaderboard.stats.SeasonResultsService.MatchView;
import dev.irmahs.leaderboard.stats.SeasonResultsService.PlayerSeasonView;
import dev.irmahs.leaderboard.stats.SeasonResultsService.SummaryView;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The public result pages: Season leaderboard, Matches and Match detail. */
@RestController
@Tag(name = "Results")
@RequestMapping("/api/orgs/{slug}/seasons/{season}")
public class SeasonResultsController {

    private final SeasonResultsService results;

    SeasonResultsController(SeasonResultsService results) {
        this.results = results;
    }

    /** A season's standings: every player's points, wins, stats and bonuses. */
    @GetMapping("/leaderboard")
    public LeaderboardView leaderboard(@PathVariable String slug, @PathVariable int season) {
        return results.leaderboard(slug, season);
    }

    /** A season in numbers: matches and games played, players, and the next match. */
    @GetMapping("/summary")
    public SummaryView summary(@PathVariable String slug, @PathVariable int season) {
        return results.summary(slug, season);
    }

    /** A season's matches, each with its best player. */
    @GetMapping("/matches")
    public List<MatchCard> matches(@PathVariable String slug, @PathVariable int season) {
        return results.matches(slug, season);
    }

    /** A player's season: their standing, and match by match. */
    @GetMapping("/players/{player}")
    public PlayerSeasonView player(@PathVariable String slug, @PathVariable int season, @PathVariable UUID player) {
        return results.player(slug, season, player);
    }

    /**
     * A match: every game's lines, and the players' totals over the match.
     *
     * @param match the match's number in the season, from 1
     */
    @GetMapping("/matches/{match}")
    public MatchView match(@PathVariable String slug, @PathVariable int season, @PathVariable int match) {
        return results.match(slug, season, match);
    }
}
