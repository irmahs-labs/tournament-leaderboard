package dev.irmahs.leaderboard.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How many requests one address may make per minute. Generous enough for a whole venue behind
 * one address on a match night, low enough that nobody can flood the sign-in or the database.
 *
 * @param signIn starts and ends of a Google sign-in (each start keeps a session row for 15 minutes)
 * @param writes changes through the API (POST, PUT, PATCH, DELETE)
 * @param reads everything else under /api
 */
@ConfigurationProperties("leaderboard.rate-limits")
record RateLimitProperties(Integer signIn, Integer writes, Integer reads) {

    RateLimitProperties {
        signIn = signIn == null ? 30 : signIn;
        writes = writes == null ? 120 : writes;
        reads = reads == null ? 1200 : reads;
    }
}
