package dev.irmahs.leaderboard.events;

import java.util.UUID;

/** Someone accepted an organisation's invitation to take a player profile: they're linked to it now. */
public record InvitationAccepted(UUID organizationId, UUID userId) {}
