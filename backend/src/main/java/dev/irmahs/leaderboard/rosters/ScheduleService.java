package dev.irmahs.leaderboard.rosters;

import dev.irmahs.leaderboard.events.MatchChanged;
import dev.irmahs.leaderboard.matches.Match;
import dev.irmahs.leaderboard.matches.Match.Plan;
import dev.irmahs.leaderboard.matches.MatchRepository;
import dev.irmahs.leaderboard.matches.MatchStatus;
import dev.irmahs.leaderboard.organizations.Organization;
import dev.irmahs.leaderboard.organizations.OrganizationService;
import dev.irmahs.leaderboard.seasons.Season;
import dev.irmahs.leaderboard.seasons.SeasonService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** The season's schedule: admins plan each match, change its plan, or call it off. */
@Service
@Transactional
public class ScheduleService {

    static final int MIN_PLACES = 2;
    static final int MAX_PLACES = 40;
    static final int MAX_LOCATION = 200;

    private final OrganizationService organizations;
    private final SeasonService seasons;
    private final MatchRepository matches;
    private final MatchPlaces places;
    private final ApplicationEventPublisher events;

    ScheduleService(
            OrganizationService organizations,
            SeasonService seasons,
            MatchRepository matches,
            MatchPlaces places,
            ApplicationEventPublisher events) {
        this.organizations = organizations;
        this.seasons = seasons;
        this.matches = matches;
        this.places = places;
        this.events = events;
    }

    /** Every match of the season, planned or not, with how full each one is. */
    @Transactional(readOnly = true)
    public Schedule schedule(String slug, int number) {
        Organization organization = organizations.requireActive(slug);
        Season season = seasons.require(slug, number);
        Map<Integer, Match> byNumber = matches.findBySeasonOrderByMatchNumber(season).stream()
                .collect(Collectors.toMap(Match::getMatchNumber, Function.identity()));
        Map<Integer, List<Attendance>> answers = places.byMatch(byNumber.values());
        Set<Integer> played = places.playedAmong(byNumber.values());
        List<ScheduledMatch> rows = IntStream.rangeClosed(1, season.getMatchCount())
                .mapToObj(matchNumber -> {
                    Match match = byNumber.get(matchNumber);
                    if (match == null) {
                        return ScheduledMatch.unplanned(matchNumber, organization.getPlayersPerMatch());
                    }
                    List<Attendance> ofMatch = answers.getOrDefault(match.getId(), List.of());
                    return ScheduledMatch.of(
                            match,
                            played.contains(match.getId()),
                            MatchPlaces.count(ofMatch, AttendanceStatus.CONFIRMED),
                            MatchPlaces.count(ofMatch, AttendanceStatus.WAITING));
                })
                .toList();
        return new Schedule(
                season.getNumber(),
                season.getName(),
                season.getFinishedAt() != null,
                organization.getPlayersPerMatch(),
                rows);
    }

    /**
     * Plans a match, or changes its plan: day, start time, where, reply-by date and places; or
     * calls it off, or puts it back on.
     *
     * @throws ResponseStatusException 400 for a wrong number or detail, 404 for an unknown season,
     *     409 once the season is over or for fewer places than players already confirmed
     */
    public Schedule plan(String slug, int number, int matchNumber, PlanInput input) {
        Organization organization = organizations.requireActive(slug);
        Season season = requireNotOver(slug, number);
        if (matchNumber < 1 || matchNumber > season.getMatchCount()) {
            throw badRequest(season.getName() + " has matches 1 to " + season.getMatchCount());
        }
        Plan plan = check(input, organization.getPlayersPerMatch());
        Match existing = matches.findBySeasonAndMatchNumber(season, matchNumber)
                .map(found -> places.lock(organization, found.getId()))
                .orElse(null);
        Match match = existing != null ? existing : matches.save(new Match(season, matchNumber, plan.date()));
        boolean wasOn = existing != null && !existing.isCancelled() && existing.getMatchDate() != null;
        List<Object> whenBefore = whenOf(match);
        requireRoomFor(match, plan.places());
        boolean roomBefore = match.isAutoPromote() && !match.isCancelled();
        int placesBefore = match.getPlaces();
        match.plan(plan);
        if (Boolean.TRUE.equals(input.cancelled())) {
            match.cancel();
        } else if (Boolean.FALSE.equals(input.cancelled())) {
            match.restore();
        }
        if (input.autoPromote() != null) {
            match.setAutoPromote(input.autoPromote());
        }
        // A place added, automatic moves turned back on, or the match back on: places may be free.
        if (plan.places() > placesBefore || !roomBefore) {
            places.fillFromWaitingList(match);
        }
        matches.flush();
        announce(match, wasOn, whenBefore);
        return schedule(slug, number);
    }

    /**
     * Tells the players when a match is first planned with a date, moved, called off or
     * put back on. A change to its places alone isn't news.
     */
    private void announce(Match match, boolean wasOn, List<Object> whenBefore) {
        boolean isOn = !match.isCancelled() && match.getMatchDate() != null;
        String change;
        if (wasOn && !isOn && match.isCancelled()) {
            change = "CANCELLED";
        } else if (!wasOn && isOn) {
            change = "PLANNED";
        } else if (isOn && !whenBefore.equals(whenOf(match))) {
            change = "MOVED";
        } else {
            return;
        }
        events.publishEvent(new MatchChanged(match.getOrganizationId(), match.getId(), change));
    }

    /** When and where a match is played, to tell whether it moved. */
    private static List<Object> whenOf(Match match) {
        return Arrays.asList(match.getMatchDate(), match.getStartTime(), match.getLocation());
    }

    private void requireRoomFor(Match match, int wanted) {
        long confirmed = places.confirmedIn(match);
        if (confirmed > wanted) {
            throw conflict(confirmed + " players are already confirmed: move some to the waiting list first");
        }
    }

    private static Plan check(PlanInput input, int defaultPlaces) {
        int places = input.places() == null ? defaultPlaces : input.places();
        if (places < MIN_PLACES || places > MAX_PLACES) {
            throw badRequest("A match has " + MIN_PLACES + " to " + MAX_PLACES + " places");
        }
        String location = input.location() == null || input.location().isBlank()
                ? null
                : input.location().strip();
        if (location != null && location.length() > MAX_LOCATION) {
            throw badRequest("Where it's played has at most " + MAX_LOCATION + " characters");
        }
        if (input.replyBy() != null && input.date() != null && input.replyBy().isAfter(input.date())) {
            throw badRequest("The reply-by date comes before the match");
        }
        return new Plan(input.date(), input.startTime(), location, input.replyBy(), places);
    }

    private Season requireNotOver(String slug, int number) {
        Season season = seasons.require(slug, number);
        if (season.getFinishedAt() != null) {
            throw conflict(season.getName() + " is over");
        }
        return season;
    }

    private static ResponseStatusException badRequest(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    private static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    /**
     * What an admin plans for a match.
     *
     * @param places nothing: the organisation's players per match
     * @param cancelled true calls it off, false puts it back on, nothing leaves it as it is
     * @param autoPromote whether the first player waiting takes a place that frees up; nothing
     *     leaves it as it is
     */
    public record PlanInput(
            LocalDate date,
            LocalTime startTime,
            String location,
            LocalDate replyBy,
            Integer places,
            Boolean cancelled,
            Boolean autoPromote) {}

    /**
     * A match on the season's schedule.
     *
     * @param id nothing until it's planned or played
     * @param played whether a game was saved for it
     */
    public record ScheduledMatch(
            Integer id,
            int number,
            LocalDate date,
            LocalTime startTime,
            String location,
            LocalDate replyBy,
            int places,
            MatchStatus status,
            boolean locked,
            boolean played,
            long confirmed,
            long waiting) {

        static ScheduledMatch unplanned(int number, int places) {
            return new ScheduledMatch(null, number, null, null, null, null, places, null, false, false, 0, 0);
        }

        static ScheduledMatch of(Match match, boolean played, long confirmed, long waiting) {
            return new ScheduledMatch(
                    match.getId(),
                    match.getMatchNumber(),
                    match.getMatchDate(),
                    match.getStartTime(),
                    match.getLocation(),
                    match.getReplyBy(),
                    match.getPlaces(),
                    match.getStatus(),
                    match.isLocked(),
                    played,
                    confirmed,
                    waiting);
        }
    }

    /** @param defaultPlaces the organisation's players per match, for a match not planned yet */
    public record Schedule(
            int number, String name, boolean finished, int defaultPlaces, List<ScheduledMatch> matches) {}
}
