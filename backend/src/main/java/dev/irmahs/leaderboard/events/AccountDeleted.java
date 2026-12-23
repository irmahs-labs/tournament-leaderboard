package dev.irmahs.leaderboard.events;

import java.util.UUID;

/** Someone is deleting their account: published just before it goes, in the same transaction. */
public record AccountDeleted(UUID userId, String email) {}
