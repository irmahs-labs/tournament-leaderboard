package dev.irmahs.leaderboard.rosters;

import dev.irmahs.leaderboard.accounts.AccountService;
import dev.irmahs.leaderboard.matches.Match;
import dev.irmahs.leaderboard.matches.MatchRepository;
import dev.irmahs.leaderboard.members.OrganizationMember;
import dev.irmahs.leaderboard.organizations.Organization;
import dev.irmahs.leaderboard.organizations.OrganizationService;
import dev.irmahs.leaderboard.seasons.Season;
import dev.irmahs.leaderboard.seasons.SeasonService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * A player's own matches: they answer "I'm in" or "Can't make it". "I'm in" takes a place while
 * there is one, and joins the waiting list after that, first come first served. Once the roster is
 * locked, only an admin changes it.
 */
@Service
@Transactional
public class MyMatchesService {

    private final AccountService accounts;
    private final OrganizationService organizations;
    private final SeasonService seasons;
    private final MatchRepository matches;
    private final AttendanceRepository attendance;
    private final MatchPlaces places;

    MyMatchesService(
            AccountService accounts,
            OrganizationService organizations,
            SeasonService seasons,
            MatchRepository matches,
            AttendanceRepository attendance,
            MatchPlaces places) {
        this.accounts = accounts;
        this.organizations = organizations;
        this.seasons = seasons;
        this.matches = matches;
        this.attendance = attendance;
        this.places = places;
    }

    /**
     * The upcoming matches of the seasons under way, with the signed-in player's answer.
     *
     * @throws ResponseStatusException 403 for someone who isn't a member
     */
    @Transactional(readOnly = true)
    public MyMatches mine(String slug, String googleSub) {
        Organization organization = organizations.requireActive(slug);
        UUID playerId = accounts.requireMember(organization, googleSub).getPlayerId();
        if (playerId == null) {
            return new MyMatches(false, List.of());
        }
        List<Season> open = seasons.newestFirst(organization.getId()).stream()
                .filter(season -> season.getFinishedAt() == null)
                .toList();
        if (open.isEmpty()) {
            return new MyMatches(true, List.of());
        }
        List<Match> inOpenSeasons = matches.findBySeasonInOrderBySeasonNumberDescMatchNumber(open);
        Set<Integer> played = places.playedAmong(inOpenSeasons);
        List<Match> upcoming = inOpenSeasons.stream()
                .filter(match -> !played.contains(match.getId()))
                .toList();
        Map<Integer, List<Attendance>> answers = places.byMatch(upcoming);
        List<MyMatch> rows = upcoming.stream()
                .map(match -> {
                    List<Attendance> ofMatch = answers.getOrDefault(match.getId(), List.of());
                    Attendance mine = ofMatch.stream()
                            .filter(answer -> answer.getPlayerId().equals(playerId))
                            .findFirst()
                            .orElse(null);
                    return new MyMatch(
                            match.getId(),
                            match.getSeason().getNumber(),
                            match.getSeason().getName(),
                            match.getMatchNumber(),
                            match.getMatchDate(),
                            match.getStartTime(),
                            match.getLocation(),
                            match.getReplyBy(),
                            match.getPlaces(),
                            (int) MatchPlaces.count(ofMatch, AttendanceStatus.CONFIRMED),
                            match.isCancelled(),
                            match.isLocked(),
                            mine == null ? null : mine.getStatus(),
                            mine == null ? null : waitingPosition(ofMatch, mine));
                })
                .toList();
        return new MyMatches(true, rows);
    }

    /**
     * The signed-in player answers: "I'm in" takes a place while there is one and joins the
     * waiting list after that; "Can't make it" gives their place or waiting spot up.
     *
     * @throws ResponseStatusException 403 for someone who isn't a member, 404 for an unknown match,
     *     409 without a player profile, or when the match is called off, played or locked
     */
    public MyMatches answer(String slug, String googleSub, int matchId, Answer answer) {
        if (answer == null) {
            throw badRequest("Say whether you're in");
        }
        Organization organization = organizations.requireActive(slug);
        OrganizationMember member = accounts.requireMember(organization, googleSub);
        UUID playerId = member.getPlayerId();
        if (playerId == null) {
            throw conflict("Claim or create your player profile first");
        }
        Match match = places.lock(organization, matchId);
        if (match.isCancelled()) {
            throw conflict("This match is called off");
        }
        if (match.isLocked()) {
            throw conflict("The roster for this match is locked: ask an admin");
        }
        if (places.isPlayed(match)) {
            throw conflict("This match was already played");
        }
        Attendance current =
                attendance.findByMatchIdAndPlayerId(match.getId(), playerId).orElse(null);
        AttendanceStatus status;
        if (answer == Answer.NO) {
            status = AttendanceStatus.DECLINED;
        } else if (current != null && !current.is(AttendanceStatus.DECLINED)) {
            // Already in or waiting: "I'm in" again changes nothing.
            status = current.getStatus();
        } else {
            // Nobody jumps the queue: with players waiting, a new "I'm in" waits too.
            boolean someoneWaiting = attendance.countByMatchIdAndStatus(match.getId(), AttendanceStatus.WAITING) > 0;
            status = places.isFull(match) || someoneWaiting ? AttendanceStatus.WAITING : AttendanceStatus.CONFIRMED;
        }
        places.answer(match, playerId, current, status, AttendanceSource.APP, member.getUserId());
        return mine(slug, googleSub);
    }

    private static Integer waitingPosition(List<Attendance> answers, Attendance mine) {
        if (!mine.is(AttendanceStatus.WAITING)) {
            return null;
        }
        return (int) answers.stream()
                        .filter(answer -> answer.is(AttendanceStatus.WAITING))
                        .filter(answer -> answer.getQueuedAt().isBefore(mine.getQueuedAt()))
                        .count()
                + 1;
    }

    private static ResponseStatusException badRequest(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    private static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    /** A player's answer in the app. */
    public enum Answer {
        YES,
        NO
    }

    /**
     * An upcoming match, as a player sees it.
     *
     * @param status their answer; nothing when they haven't answered
     * @param position their place on the waiting list, from 1; nothing when they aren't on it
     */
    public record MyMatch(
            int id,
            int seasonNumber,
            String seasonName,
            int number,
            LocalDate date,
            LocalTime startTime,
            String location,
            LocalDate replyBy,
            int places,
            int confirmed,
            boolean cancelled,
            boolean locked,
            AttendanceStatus status,
            Integer position) {}

    /** @param player whether they have a player profile here, needed to answer */
    public record MyMatches(boolean player, List<MyMatch> matches) {}
}
