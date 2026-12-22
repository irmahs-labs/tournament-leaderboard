package dev.irmahs.leaderboard.rosters;

import dev.irmahs.leaderboard.openapi.Refuses;
import dev.irmahs.leaderboard.rosters.MyMatchesService.Answer;
import dev.irmahs.leaderboard.rosters.MyMatchesService.MyMatches;
import dev.irmahs.leaderboard.rosters.RosterService.Roster;
import dev.irmahs.leaderboard.rosters.ScheduleService.PlanInput;
import dev.irmahs.leaderboard.rosters.ScheduleService.Schedule;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The admins' Schedule and Match roster screens, and players answering for a match. */
@RestController
@Tag(name = "Schedule and rosters")
public class RosterController {

    private static final String ADMIN = "/api/orgs/{slug}/admin";

    private final ScheduleService schedules;
    private final RosterService rosters;
    private final MyMatchesService myMatches;

    RosterController(ScheduleService schedules, RosterService rosters, MyMatchesService myMatches) {
        this.schedules = schedules;
        this.rosters = rosters;
        this.myMatches = myMatches;
    }

    /** The season's schedule: every match, planned or not. */
    @GetMapping(ADMIN + "/seasons/{number}/schedule")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    public Schedule schedule(@PathVariable String slug, @PathVariable int number) {
        return schedules.schedule(slug, number);
    }

    /**
     * Plans a match or changes its plan, calls it off, or puts it back on.
     *
     * @param match the match's number in the season, from 1
     */
    @PutMapping(ADMIN + "/seasons/{number}/schedule/{match}")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    @Refuses(status = 409, when = "The season is over, or more players are confirmed than there would be places")
    public Schedule plan(
            @PathVariable String slug,
            @PathVariable int number,
            @PathVariable int match,
            @RequestBody PlanInput input) {
        return schedules.plan(slug, number, match, input);
    }

    /**
     * A match's roster: who's in, who's waiting, who can't make it, and who hasn't answered.
     *
     * @param match the match's id, from the schedule
     */
    @GetMapping(ADMIN + "/matches/{match}/roster")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    public Roster roster(@PathVariable String slug, @PathVariable int match) {
        return rosters.roster(slug, match);
    }

    /**
     * Writes a player's answer down for them, even once the roster is locked.
     *
     * @param match the match's id, from the schedule
     */
    @PutMapping(ADMIN + "/matches/{match}/roster/{player}")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    @Refuses(status = 409, when = "The match is full, or called off")
    public Roster setAnswer(
            @PathVariable String slug,
            @PathVariable int match,
            @PathVariable UUID player,
            @RequestBody AnswerStatusInput input,
            @AuthenticationPrincipal OidcUser admin) {
        if (input.status() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Say where they go");
        }
        return rosters.setAnswer(slug, admin.getSubject(), match, player, input.status());
    }

    /**
     * Clears a player's answer.
     *
     * @param match the match's id, from the schedule
     */
    @DeleteMapping(ADMIN + "/matches/{match}/roster/{player}")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    @Refuses(status = 409, when = "The match is called off")
    public Roster clearAnswer(
            @PathVariable String slug,
            @PathVariable int match,
            @PathVariable UUID player,
            @AuthenticationPrincipal OidcUser admin) {
        return rosters.setAnswer(slug, admin.getSubject(), match, player, null);
    }

    /**
     * Puts the waiting list in a new order.
     *
     * @param match the match's id, from the schedule
     */
    @PutMapping(ADMIN + "/matches/{match}/waiting")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    @Refuses(status = 409, when = "The list isn't exactly who's waiting: it changed in the meantime")
    public Roster reorder(@PathVariable String slug, @PathVariable int match, @RequestBody OrderInput input) {
        return rosters.reorder(slug, match, input.players());
    }

    /**
     * Reminds the players with an account who haven't answered.
     *
     * @param match the match's id, from the schedule
     */
    @PostMapping(ADMIN + "/matches/{match}/remind")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    @Refuses(status = 409, when = "The match is called off, locked or played")
    public Reminder remind(@PathVariable String slug, @PathVariable int match) {
        return new Reminder(rosters.remind(slug, match));
    }

    /**
     * Locks the roster, so players can't change their answer.
     *
     * @param match the match's id, from the schedule
     */
    @PostMapping(ADMIN + "/matches/{match}/lock")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    public Roster lock(@PathVariable String slug, @PathVariable int match) {
        return rosters.setLocked(slug, match, true);
    }

    /**
     * Unlocks the roster. The first players waiting take any free place, unless the admins decide by
     * hand.
     *
     * @param match the match's id, from the schedule
     */
    @DeleteMapping(ADMIN + "/matches/{match}/lock")
    @PreAuthorize("@orgAccess.isAdmin(#slug, authentication)")
    public Roster unlock(@PathVariable String slug, @PathVariable int match) {
        return rosters.setLocked(slug, match, false);
    }

    /** The signed-in player's upcoming matches in every season under way, with their answers. */
    @GetMapping("/api/orgs/{slug}/me/matches")
    @Refuses(status = 403, when = "Not a member of the organisation")
    public MyMatches mine(@PathVariable String slug, @AuthenticationPrincipal OidcUser user) {
        return myMatches.mine(slug, user.getSubject());
    }

    /**
     * Answers for a match. YES takes a place while there is one and nobody waits, and joins the
     * waiting list after that; NO gives the place up.
     *
     * @param match the match's id, from the player's matches
     */
    @PutMapping("/api/orgs/{slug}/matches/{match}/attendance")
    @Refuses(status = 403, when = "Not a member of the organisation, or the CSRF token is missing")
    @Refuses(status = 409, when = "They have no player profile here, or the match is called off, locked or played")
    public MyMatches answer(
            @PathVariable String slug,
            @PathVariable int match,
            @RequestBody AnswerInput input,
            @AuthenticationPrincipal OidcUser user) {
        return myMatches.answer(slug, user.getSubject(), match, input.answer());
    }

    public record AnswerStatusInput(AttendanceStatus status) {}

    public record AnswerInput(Answer answer) {}

    /** @param players how many players were reminded */
    public record Reminder(int players) {}

    /** The players waiting, first to move up first. */
    public record OrderInput(List<UUID> players) {}
}
