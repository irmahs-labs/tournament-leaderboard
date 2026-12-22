package dev.irmahs.leaderboard.stats;

import dev.irmahs.leaderboard.matches.Game;
import dev.irmahs.leaderboard.players.Player;
import dev.irmahs.leaderboard.seasons.BonusAward;
import dev.irmahs.leaderboard.seasons.SeasonBonus;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** One player's line in one game: their stats, whether they won, and the bonuses they got. */
@Entity
@Table(name = "game_stats")
public class GameStat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false, updatable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false, updatable = false)
    private Player player;

    /** Nothing when the game recorded no stat at all: that's how an empty line reads back. */
    @Embedded
    private StatLine line;

    @Column(nullable = false)
    private boolean win;

    @ManyToMany
    @JoinTable(
            name = "game_stat_bonuses",
            joinColumns = @JoinColumn(name = "game_stat_id"),
            inverseJoinColumns = @JoinColumn(name = "bonus_id"))
    private Set<SeasonBonus> bonuses = new HashSet<>();

    protected GameStat() {}

    public GameStat(Game game, Player player, StatLine line, boolean win) {
        this.game = game;
        this.player = player;
        this.line = line;
        this.win = win;
    }

    public void award(SeasonBonus bonus) {
        bonuses.add(bonus);
    }

    /** Takes a bonus away, before the bonus itself is removed from its season. */
    public void withdraw(SeasonBonus bonus) {
        bonuses.remove(bonus);
    }

    /** Replaces the automatic bonuses the line won; the manual ones an admin ticked stay. */
    public void reaward(Set<SeasonBonus> automatic) {
        bonuses.removeIf(bonus -> bonus.getAward() != BonusAward.MANUAL);
        bonuses.addAll(automatic);
    }

    public Integer getId() {
        return id;
    }

    public Game getGame() {
        return game;
    }

    public Player getPlayer() {
        return player;
    }

    public StatLine getLine() {
        return line == null ? StatLine.of(Map.of()) : line;
    }

    public boolean isWin() {
        return win;
    }

    public Set<SeasonBonus> getBonuses() {
        return Collections.unmodifiableSet(bonuses);
    }
}
