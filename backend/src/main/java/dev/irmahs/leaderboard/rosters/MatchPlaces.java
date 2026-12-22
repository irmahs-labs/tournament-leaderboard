package dev.irmahs.leaderboard.rosters;

import dev.irmahs.leaderboard.matches.GameRepository;
import dev.irmahs.leaderboard.matches.Match;
import dev.irmahs.leaderboard.matches.MatchRepository;
import dev.irmahs.leaderboard.organizations.Organization;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * A match's places and its waiting list, for the admins' screens and the players' answers alike.
 * Every change to a roster locks the match's row first, so two players taking the last place are
 * handled one after the other.
 */
@Component
class MatchPlaces {

    private final MatchRepository matches;
    private final GameRepository games;
    private final AttendanceRepository attendance;
    private final ApplicationEventPublisher events;

    MatchPlaces(
            MatchRepository matches,
            GameRepository games,
            AttendanceRepository attendance,
            ApplicationEventPublisher events) {
        this.matches = matches;
        this.games = games;
        this.attendance = attendance;
        this.events = events;
    }

    /**
     * The match, its row locked until the transaction ends.
     *
     * @throws ResponseStatusException 404 when the organisation has no such match
     */
    Match lock(Organization organization, int matchId) {
        return matches.lockById(matchId, organization.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There's no such match"));
    }

    /**
     * Writes an answer down, or clears it. A place it frees goes to the first player waiting.
     *
     * @param current their answer so far; nothing when they haven't answered
     * @param status nothing clears their answer
     */
    void answer(
            Match match, UUID playerId, Attendance current, AttendanceStatus status, AttendanceSource source, UUID by) {
        boolean wasIn = current != null && current.is(AttendanceStatus.CONFIRMED);
        if (status != null) {
            Attendance answer =
                    current != null ? current : new Attendance(match.getId(), playerId, match.getOrganizationId());
            answer.answer(status, source, by, Instant.now());
            attendance.save(answer);
        } else if (current != null) {
            attendance.delete(current);
        }
        attendance.flush();
        if (wasIn && status != AttendanceStatus.CONFIRMED) {
            fillFromWaitingList(match);
        }
    }

    /**
     * After a place frees up (a confirmed player leaves, a place is added, automatic moves or the
     * match are back on, the roster is unlocked): while there's a free place, the first player
     * waiting takes it, unless the roster is locked, the match is called off, or the admins decide
     * by hand. Each move is published.
     */
    void fillFromWaitingList(Match match) {
        if (match.isLocked() || match.isCancelled() || !match.isAutoPromote()) {
            return;
        }
        long confirmed = confirmedIn(match);
        for (Attendance next : waitingInOrder(match)) {
            if (confirmed >= match.getPlaces()) {
                break;
            }
            next.answer(AttendanceStatus.CONFIRMED, AttendanceSource.WAITING_LIST, null, Instant.now());
            confirmed++;
            events.publishEvent(new MovedUp(match.getOrganizationId(), match.getId(), next.getPlayerId()));
        }
        attendance.flush();
    }

    /** The waiting list, in the order it moves up. */
    List<Attendance> waitingInOrder(Match match) {
        return attendance.findByMatchId(match.getId()).stream()
                .filter(answer -> answer.is(AttendanceStatus.WAITING))
                .sorted(Comparator.comparing(Attendance::getQueuedAt))
                .toList();
    }

    long confirmedIn(Match match) {
        return attendance.countByMatchIdAndStatus(match.getId(), AttendanceStatus.CONFIRMED);
    }

    boolean isFull(Match match) {
        return confirmedIn(match) >= match.getPlaces();
    }

    /** Whether a game was saved for the match. */
    boolean isPlayed(Match match) {
        return games.countByMatch(match) > 0;
    }

    /** The ids of those matches that have games saved, in one query rather than one per match. */
    Set<Integer> playedAmong(Collection<Match> some) {
        return some.isEmpty() ? Set.of() : games.matchIdsWithGames(some);
    }

    /** These matches' answers, by match. */
    Map<Integer, List<Attendance>> byMatch(Collection<Match> ofMatches) {
        return attendance.findByMatchIdIn(ofMatches.stream().map(Match::getId).toList()).stream()
                .collect(Collectors.groupingBy(Attendance::getMatchId));
    }

    /** How many of these answers are of one kind. */
    static long count(List<Attendance> answers, AttendanceStatus status) {
        return answers.stream().filter(answer -> answer.is(status)).count();
    }
}
