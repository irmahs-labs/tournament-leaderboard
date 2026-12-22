package dev.irmahs.leaderboard.stats;

import dev.irmahs.leaderboard.matches.Game;
import dev.irmahs.leaderboard.matches.Match;
import dev.irmahs.leaderboard.seasons.Season;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface GameStatRepository extends JpaRepository<GameStat, Integer> {

    /** Every line of a season, with its player and their rank, game, match and bonuses already loaded. */
    @Query("""
            select distinct line from GameStat line
            join fetch line.player player
            left join fetch player.currentRank
            join fetch line.game game
            join fetch game.match match
            left join fetch line.bonuses
            where match.season = :season
            """)
    List<GameStat> findBySeason(Season season);

    /** The same, for one match. */
    @Query("""
            select distinct line from GameStat line
            join fetch line.player player
            left join fetch player.currentRank
            join fetch line.game game
            join fetch game.match match
            left join fetch line.bonuses
            where match = :match
            """)
    List<GameStat> findByMatch(Match match);

    /** Every line of one game, with its player and bonuses already loaded. */
    @Query("""
            select distinct line from GameStat line
            join fetch line.player
            left join fetch line.bonuses
            where line.game = :game
            """)
    List<GameStat> findByGame(Game game);
}
