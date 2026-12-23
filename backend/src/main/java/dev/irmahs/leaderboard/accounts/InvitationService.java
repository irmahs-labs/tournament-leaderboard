package dev.irmahs.leaderboard.accounts;

import dev.irmahs.leaderboard.events.InvitationAccepted;
import dev.irmahs.leaderboard.members.OrganizationMember;
import dev.irmahs.leaderboard.members.OrganizationMemberRepository;
import dev.irmahs.leaderboard.organizations.OrganizationService;
import dev.irmahs.leaderboard.players.Player;
import dev.irmahs.leaderboard.players.PlayerRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Invitations to take a player profile: an admin typed someone's Google email on a player. Anyone
 * can create an organisation and type any email, so nothing happens until that person accepts:
 * they aren't a member, and the organisation's admins don't learn that the account exists.
 */
@Service
@Transactional
public class InvitationService {

    private final AppUserRepository users;
    private final PlayerRepository players;
    private final OrganizationMemberRepository members;
    private final OrganizationService organizations;
    private final IdentityService identity;
    private final ApplicationEventPublisher events;

    InvitationService(
            AppUserRepository users,
            PlayerRepository players,
            OrganizationMemberRepository members,
            OrganizationService organizations,
            IdentityService identity,
            ApplicationEventPublisher events) {
        this.users = users;
        this.players = players;
        this.members = members;
        this.organizations = organizations;
        this.identity = identity;
        this.events = events;
    }

    /**
     * The invitations waiting for this account, by organisation name. One for an organisation
     * where they already have a profile, or for a profile someone else took, isn't listed.
     */
    @Transactional(readOnly = true)
    List<Invitation> waitingFor(AppUser user) {
        return players.findByExpectedEmailIgnoreCase(user.getEmail()).stream()
                .filter(player -> canTake(user, player))
                .flatMap(player -> organizations.findActive(player.getOrganizationId()).stream()
                        .map(organization -> new Invitation(
                                player.getId(), player.getRiotId(), organization.getSlug(), organization.getName())))
                .sorted(Comparator.comparing(Invitation::organization, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * The signed-in person takes the profile: they join the organisation as a player if they aren't
     * a member yet, and are linked to it. The email is then used up, and a claim they had waiting
     * there is cancelled.
     *
     * @throws ResponseStatusException 404 when no such invitation waits for them
     */
    public void accept(String googleSub, UUID playerId) {
        AppUser user = users.require(googleSub);
        Player player = require(user, playerId);
        if (!canTake(user, player)) {
            throw notFound();
        }
        OrganizationMember member = membership(user, player)
                .orElseGet(() -> members.save(OrganizationMember.player(user.getId(), player.getOrganizationId())));
        identity.link(member, player);
        events.publishEvent(new InvitationAccepted(player.getOrganizationId(), user.getId()));
    }

    /**
     * The signed-in person refuses the profile: it no longer waits for their email.
     *
     * @throws ResponseStatusException 404 when no such invitation waits for them
     */
    public void decline(String googleSub, UUID playerId) {
        require(users.require(googleSub), playerId).expectEmail(null);
    }

    private Player require(AppUser user, UUID playerId) {
        return players.findForUpdate(playerId)
                .filter(player -> user.getEmail().equalsIgnoreCase(player.getExpectedEmail()))
                .filter(player ->
                        organizations.findActive(player.getOrganizationId()).isPresent())
                .orElseThrow(InvitationService::notFound);
    }

    /** Whether neither the person nor the profile is linked already. */
    private boolean canTake(AppUser user, Player player) {
        return membership(user, player).map(OrganizationMember::getPlayerId).isEmpty()
                && !members.existsByOrganizationIdAndPlayerId(player.getOrganizationId(), player.getId());
    }

    private Optional<OrganizationMember> membership(AppUser user, Player player) {
        return members.findById(new OrganizationMember.Key(user.getId(), player.getOrganizationId()));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "There's no such invitation");
    }

    /**
     * A player profile waiting for the signed-in person.
     *
     * @param playerId the profile, to accept or decline
     * @param riotId the profile's Riot ID, as the organisation's admins typed it
     * @param slug the organisation's address
     * @param organization the organisation's name
     */
    public record Invitation(UUID playerId, String riotId, String slug, String organization) {}
}
