package dev.irmahs.leaderboard.members;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, OrganizationMember.Key> {

    boolean existsByOrganizationIdAndOwnerTrue(UUID organizationId);

    /** Every organisation's owner. */
    List<OrganizationMember> findByOwnerTrue();

    /** How many members each organisation has; one with none isn't listed. */
    @Query("""
            select new dev.irmahs.leaderboard.members.MemberCount(m.organizationId, count(m))
            from OrganizationMember m group by m.organizationId""")
    List<MemberCount> countByOrganization();

    long countByOrganizationIdAndRole(UUID organizationId, MemberRole role);

    /** Whether this is the Google email of the account signed in with this Google id. */
    @Query("select count(u) > 0 from AppUser u where u.googleSub = :googleSub and lower(u.email) = lower(:email)")
    boolean isEmailOf(String googleSub, String email);

    boolean existsByOrganizationIdAndPlayerId(UUID organizationId, UUID playerId);

    /** The members already linked to a player. */
    List<OrganizationMember> findByOrganizationIdAndPlayerIdNotNull(UUID organizationId);

    /** The organisation's players linked to an account. */
    default Set<UUID> linkedPlayerIds(UUID organizationId) {
        return findByOrganizationIdAndPlayerIdNotNull(organizationId).stream()
                .map(OrganizationMember::getPlayerId)
                .collect(Collectors.toSet());
    }

    /** Someone's memberships linked to a player profile, in every organisation they're in. */
    List<OrganizationMember> findByUserIdAndPlayerIdNotNull(UUID userId);

    /** How many organisations someone owns. */
    long countByUserIdAndOwnerTrue(UUID userId);

    /** The organisation's members, the earliest first. */
    List<OrganizationMember> findByOrganizationIdOrderByJoinedAt(UUID organizationId);

    /** An account's memberships of active organisations, by organisation name. */
    @Query("""
            select new dev.irmahs.leaderboard.members.Membership(o.slug, o.name, m.role, m.owner, m.playerId)
            from OrganizationMember m, Organization o
            where o.id = m.organizationId and m.userId = :userId
            and o.status = dev.irmahs.leaderboard.organizations.OrganizationStatus.ACTIVE
            order by o.name
            """)
    List<Membership> findMemberships(UUID userId);

    /** An account's memberships of organisations the platform admin suspended, by name. */
    @Query("""
            select new dev.irmahs.leaderboard.members.Membership(o.slug, o.name, m.role, m.owner, m.playerId)
            from OrganizationMember m, Organization o
            where o.id = m.organizationId and m.userId = :userId
            and o.status = dev.irmahs.leaderboard.organizations.OrganizationStatus.SUSPENDED
            order by o.name
            """)
    List<Membership> findSuspendedMemberships(UUID userId);
}
