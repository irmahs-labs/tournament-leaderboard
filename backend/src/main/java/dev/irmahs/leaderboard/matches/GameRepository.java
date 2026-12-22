package dev.irmahs.leaderboard.matches;

import dev.irmahs.leaderboard.seasons.Season;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GameRepository extends JpaRepository<Game, Integer> {

    Optional<Game> findByMatchAndGameNumber(Match match, int gameNumber);

    long countByMatch(Match match);

    /** Which of these matches have at least one game saved: one query for the lot. */
    @Query("select distinct game.match.id from Game game where game.match in :matches")
    Set<Integer> matchIdsWithGames(Collection<Match> matches);

    /** The season's latest saved game that comes before this one. */
    @Query("""
            select game from Game game join game.match match
            where match.season = :season
            and (match.matchNumber < :matchNumber
                 or (match.matchNumber = :matchNumber and game.gameNumber < :gameNumber))
            and exists (select 1 from GameStat line where line.game = game)
            order by match.matchNumber desc, game.gameNumber desc
            limit 1
            """)
    Optional<Game> findLastSavedBefore(Season season, int matchNumber, int gameNumber);
}
