package dev.irmahs.leaderboard.rosters;

import dev.irmahs.leaderboard.accounts.AccountService;
import dev.irmahs.leaderboard.accounts.AppUser;
import dev.irmahs.leaderboard.matches.Match;
import dev.irmahs.leaderboard.matches.MatchRepository;
import dev.irmahs.leaderboard.matches.MatchStatus;
import dev.irmahs.leaderboard.members.OrganizationMemberRepository;
import dev.irmahs.leaderboard.organizations.Organization;
import dev.irmahs.leaderboard.organizations.OrganizationService;
import dev.irmahs.leaderboard.players.Player;
import dev.irmahs.leaderboard.players.PlayerRepository;
import dev.irmahs.leaderboard.seasons.Season;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * One match's roster, for the admins: who's in, who's waiting, who can't make it. They answer for
 * anyone, order the waiting list, lock the roster, and remind the players who haven't answered.
 */
@Service
@Transactional
public class RosterService {

    private final AccountService accounts;
    private final OrganizationService organizations;
    private final OrganizationMemberRepository members;
    private final PlayerRepository players;
    private final MatchRepository matches;
    private final AttendanceRepository attendance;
    private final MatchPlaces places;
    private final ApplicationEventPublisher events;

    RosterService(
            AccountService accounts,
            OrganizationService organizations,
            OrganizationMemberRepository members,
            PlayerRepository players,
            MatchRepository matches,
            AttendanceRepository attendance,
            MatchPlaces places,
            ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.organizations = organizations;
        this.members = members;
        this.players = players;
        this.matches = matches;
        this.attendance = attendance;
        this.places = places;
        this.events = events;
    }

    /** Who's in, who's waiting, who can't make it, and every other player, still available. */
    @Transactional(readOnly = true)
    public Roster roster(String slug, int matchId) {
        Organization organization = organizations.requireActive(slug);
        return rosterOf(requireMatch(organization, matchId));
    }

    /**
     * An admin writes someone's answer down, or clears it: any player of the organisation, players
     * without an account too, and even once the roster is locked.
     *
     * @param status nothing clears their answer
     * @throws ResponseStatusException 404 for an unknown match or player, 409 when the match is full
     *     or called off
     */
    public Roster setAnswer(String slug, String adminSub, int matchId, UUID playerId, AttendanceStatus status) {
        Organization organization = organizations.requireActive(slug);
        Match match = places.lock(organization, matchId);
        if (match.isCancelled()) {
            throw conflict("This match is called off");
        }
        players.findByIdAndOrganizationId(playerId, organization.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There's no such player"));
        Attendance answer =
                attendance.findByMatchIdAndPlayerId(match.getId(), playerId).orElse(null);
        boolean wasIn = answer != null && answer.is(AttendanceStatus.CONFIRMED);
        if (status == AttendanceStatus.CONFIRMED && !wasIn && places.isFull(match)) {
            throw conflict("This match is full: add a place, or move someone first");
        }
        places.answer(
                match,
                playerId,
                answer,
                status,
                AttendanceSource.ADMIN,
                accounts.requireUser(adminSub).getId());
        return rosterOf(match);
    }

    /** Locks the roster, so players can't change their answer, or unlocks it. */
    public Roster setLocked(String slug, int matchId, boolean locked) {
        Organization organization = organizations.requireActive(slug);
        Match match = places.lock(organization, matchId);
        if (locked) {
            match.lock(Instant.now());
        } else {
            match.unlock();
            places.fillFromWaitingList(match);
        }
        matches.flush();
        return rosterOf(match);
    }

    /**
     * Puts the waiting list in the order the admin gives, first to move up first.
     *
     * @throws ResponseStatusException 404 for an unknown match, 409 when the list given isn't
     *     exactly who's waiting, because it changed in the meantime
     */
    public Roster reorder(String slug, int matchId, List<UUID> order) {
        Organization organization = organizations.requireActive(slug);
        Match match = places.lock(organization, matchId);
        List<Attendance> waiting = places.waitingInOrder(match);
        Map<UUID, Attendance> byPlayer =
                waiting.stream().collect(Collectors.toMap(Attendance::getPlayerId, Function.identity()));
        if (order == null
                || order.size() != waiting.size()
                || !byPlayer.keySet().containsAll(order)) {
            throw conflict("The waiting list changed in the meantime: reload and try again");
        }
        // The same times, handed out in the new order.
        List<Instant> times = waiting.stream().map(Attendance::getQueuedAt).toList();
        for (int i = 0; i < order.size(); i++) {
            byPlayer.get(order.get(i)).requeue(times.get(i));
        }
        attendance.flush();
        return rosterOf(match);
    }

    /**
     * Reminds the players with an account who haven't answered.
     *
     * @return how many were reminded
     * @throws ResponseStatusException 404 for an unknown match, 409 when it's called off, locked
     *     or played
     */
    public int remind(String slug, int matchId) {
        Organization organization = organizations.requireActive(slug);
        Match match = requireMatch(organization, matchId);
        if (match.isCancelled() || match.isLocked() || places.isPlayed(match)) {
            throw conflict("Only an open match's players are reminded");
        }
        List<UUID> notAnswered = notAnswered(match);
        events.publishEvent(new Reminded(organization.getId(), match.getId(), notAnswered));
        return notAnswered.size();
    }

    /**
     * The players with an account who haven't answered yet: the ones a reminder reaches. A player
     * without an account is answered for by an admin.
     */
    public List<UUID> notAnswered(Match match) {
        Set<UUID> answered = attendance.findByMatchId(match.getId()).stream()
                .map(Attendance::getPlayerId)
                .collect(Collectors.toSet());
        return members.linkedPlayerIds(match.getOrganizationId()).stream()
                .filter(id -> !answered.contains(id))
                .toList();
    }

    private Roster rosterOf(Match match) {
        List<Attendance> answers = attendance.findByMatchId(match.getId());
        Set<UUID> answered = answers.stream().map(Attendance::getPlayerId).collect(Collectors.toSet());
        // Every player of the organisation, by Riot ID: those who haven't answered are available.
        List<Player> everyone = players.findByOrganizationIdOrderByRiotId(match.getOrganizationId());
        Map<UUID, String> riotIds = everyone.stream().collect(Collectors.toMap(Player::getId, Player::getRiotId));
        List<UUID> noAnswerIds = everyone.stream()
                .map(Player::getId)
                .filter(id -> !answered.contains(id))
                .toList();
        Set<UUID> linked = members.linkedPlayerIds(match.getOrganizationId());
        Map<UUID, AppUser> admins = accounts.usersById(answers.stream()
                .map(Attendance::getAnsweredBy)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        // The waiting list in the order it moves up; the others in the order they answered.
        Map<AttendanceStatus, List<RosterLine>> lists = answers.stream()
                .sorted(Comparator.comparing(
                        answer -> answer.getQueuedAt() != null ? answer.getQueuedAt() : answer.getAnsweredAt()))
                .collect(Collectors.groupingBy(
                        Attendance::getStatus,
                        Collectors.mapping(
                                answer -> {
                                    AppUser by = admins.get(answer.getAnsweredBy());
                                    return new RosterLine(
                                            answer.getPlayerId(),
                                            riotIds.get(answer.getPlayerId()),
                                            linked.contains(answer.getPlayerId()),
                                            answer.getSource(),
                                            answer.getAnsweredAt(),
                                            by == null ? null : by.getDisplayName());
                                },
                                Collectors.toList())));
        List<RosterLine> noAnswer = noAnswerIds.stream()
                .map(id -> new RosterLine(id, riotIds.get(id), linked.contains(id), null, null, null))
                .toList();
        Season season = match.getSeason();
        return new Roster(
                match.getId(),
                season.getNumber(),
                season.getName(),
                match.getMatchNumber(),
                match.getMatchDate(),
                match.getStartTime(),
                match.getLocation(),
                match.getReplyBy(),
                match.getPlaces(),
                match.getStatus(),
                match.isLocked(),
                match.isAutoPromote(),
                places.isPlayed(match),
                lists.getOrDefault(AttendanceStatus.CONFIRMED, List.of()),
                lists.getOrDefault(AttendanceStatus.WAITING, List.of()),
                lists.getOrDefault(AttendanceStatus.DECLINED, List.of()),
                noAnswer);
    }

    private Match requireMatch(Organization organization, int matchId) {
        return matches.findByIdAndOrganizationId(matchId, organization.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There's no such match"));
    }

    private static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    /**
     * A player on a roster.
     *
     * @param account whether they're linked to an account, so can answer themselves
     * @param source how their answer came in; nothing when they haven't answered
     * @param answeredBy the name of who answered, while they have an account
     */
    public record RosterLine(
            UUID playerId,
            String riotId,
            boolean account,
            AttendanceSource source,
            Instant answeredAt,
            String answeredBy) {}

    /**
     * A match's roster.
     *
     * @param waiting in the order they'll move up
     * @param noAnswer every other player of the organisation, by Riot ID: still available
     */
    public record Roster(
            int id,
            int seasonNumber,
            String seasonName,
            int number,
            LocalDate date,
            LocalTime startTime,
            String location,
            LocalDate replyBy,
            int places,
            MatchStatus status,
            boolean locked,
            boolean autoPromote,
            boolean played,
            List<RosterLine> confirmed,
            List<RosterLine> waiting,
            List<RosterLine> declined,
            List<RosterLine> noAnswer) {}
}
