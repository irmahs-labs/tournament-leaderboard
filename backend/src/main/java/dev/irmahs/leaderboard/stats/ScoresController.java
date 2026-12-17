package dev.irmahs.leaderboard.stats;

import dev.irmahs.leaderboard.stats.ScoresService.CheckedLine;
import dev.irmahs.leaderboard.stats.ScoresService.GameScores;
import dev.irmahs.leaderboard.stats.ScoresService.GameScoresInput;
import dev.irmahs.leaderboard.stats.ScoresService.PreviousRoster;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The Enter scores screen. Admins of the organisation only. */
@RestController
@Tag(name = "Scores (admin)")
@RequestMapping("/api/orgs/{slug}/admin/seasons/{season}")
@PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
public class ScoresController {

    private static final String GAME = "/matches/{match}/games/{game}";

    private final ScoresService scores;

    ScoresController(ScoresService scores) {
        this.scores = scores;
    }

    /**
     * A game's scores, or no lines when it hasn't been saved.
     *
     * @param match the match's number in the season, from 1
     */
    @GetMapping(GAME)
    public GameScores load(
            @PathVariable String slug, @PathVariable int season, @PathVariable int match, @PathVariable int game) {
        return scores.load(slug, season, match, game);
    }

    /**
     * Saves a game's scores, replacing the ones it has. Creates the match, the game and any new
     * player as needed, and works out the automatic bonuses.
     *
     * @param match the match's number in the season, from 1
     */
    @PutMapping(GAME)
    public GameScores save(
            @PathVariable String slug,
            @PathVariable int season,
            @PathVariable int match,
            @PathVariable int game,
            @RequestBody GameScoresInput input) {
        return scores.save(slug, season, match, game, input);
    }

    /**
     * Removes a game and its scores. The match stays, with its date.
     *
     * @param match the match's number in the season, from 1
     */
    @DeleteMapping(GAME)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(
            @PathVariable String slug, @PathVariable int season, @PathVariable int match, @PathVariable int game) {
        scores.clear(slug, season, match, game);
    }

    /**
     * The players of the season's latest saved game before this one.
     *
     * @param match the match's number in the season, from 1
     */
    @GetMapping(GAME + "/previous-roster")
    public PreviousRoster previousRoster(
            @PathVariable String slug, @PathVariable int season, @PathVariable int match, @PathVariable int game) {
        return scores.previousRoster(slug, season, match, game);
    }

    /**
     * The automatic bonuses each line would win, without saving anything.
     *
     * @param lines each line's stats and whether the player won, in the form's order
     * @return each line's bonus codes, in the same order
     */
    @PostMapping("/bonus-check")
    public List<List<String>> checkBonuses(
            @PathVariable String slug, @PathVariable int season, @RequestBody List<CheckedLine> lines) {
        return scores.checkBonuses(slug, season, lines);
    }
}
