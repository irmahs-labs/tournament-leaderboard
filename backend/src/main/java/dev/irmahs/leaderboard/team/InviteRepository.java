package dev.irmahs.leaderboard.team;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface InviteRepository extends JpaRepository<Invite, UUID> {

    Optional<Invite> findByCodeHash(byte[] codeHash);

    /** The same invite, its row locked until the transaction ends, so it can't be used twice at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invite from Invite invite where invite.codeHash = :codeHash")
    Optional<Invite> findForUpdate(byte[] codeHash);

    /** The organisation's invites that can still be used, the soonest to expire first. */
    @Query("""
            select invite from Invite invite
            where invite.organizationId = :organizationId and invite.revokedAt is null
            and invite.expiresAt > :now and invite.useCount = 0
            order by invite.expiresAt
            """)
    List<Invite> findWaiting(UUID organizationId, Instant now);

    /** Every invite that can still be used and was made by this account, or for its email. */
    @Query("""
            select invite from Invite invite
            where (invite.invitedBy = :userId or lower(invite.email) = lower(:email))
            and invite.revokedAt is null and invite.expiresAt > :now and invite.useCount = 0
            """)
    List<Invite> findWaitingByOrFor(UUID userId, String email, Instant now);

    Optional<Invite> findByIdAndOrganizationId(UUID id, UUID organizationId);

    /** Forgets every invite that expired before this moment, used, revoked or neither. */
    @Modifying
    @Query("delete from Invite invite where invite.expiresAt < :before")
    void forgetExpiredBefore(Instant before);
}
