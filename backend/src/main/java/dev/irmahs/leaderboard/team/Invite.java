package dev.irmahs.leaderboard.team;

import dev.irmahs.leaderboard.members.MemberRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A code that adds someone to an organisation. Only a hash of the code is kept, so the database
 * can't give a working code back. It makes one Google account an admin, once.
 */
@Entity
@Table(name = "organization_invites")
public class Invite {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID organizationId;

    /** The only Google email that can use it. */
    @Column(updatable = false)
    private String email;

    // The table also allows codes to share, for players and for several uses. Nothing makes those,
    // so these three never change.

    @Column(nullable = false, updatable = false)
    private String kind = "PERSONAL";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private MemberRole role = MemberRole.ADMIN;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(updatable = false)
    private Integer maxUses = 1;

    @Column(nullable = false, unique = true, updatable = false)
    private byte[] codeHash;

    @Column(updatable = false)
    private UUID invitedBy;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false, updatable = false)
    private Instant expiresAt;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(nullable = false)
    private int useCount;

    private Instant revokedAt;

    protected Invite() {}

    /** An invite for one Google account to become an admin, usable once. */
    Invite(UUID organizationId, String email, byte[] codeHash, UUID invitedBy, Instant expiresAt) {
        this.organizationId = organizationId;
        this.email = email;
        this.codeHash = codeHash;
        this.invitedBy = invitedBy;
        this.expiresAt = expiresAt;
    }

    /** What the invite is at this moment: usable, or why not. */
    public InviteState state(Instant now) {
        if (revokedAt != null) {
            return InviteState.REVOKED;
        }
        if (useCount > 0) {
            return InviteState.USED;
        }
        return now.isBefore(expiresAt) ? InviteState.VALID : InviteState.EXPIRED;
    }

    void use() {
        useCount = 1;
    }

    void revoke(Instant at) {
        if (revokedAt == null) {
            revokedAt = at;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getEmail() {
        return email;
    }

    public MemberRole getRole() {
        return role;
    }

    public UUID getInvitedBy() {
        return invitedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
