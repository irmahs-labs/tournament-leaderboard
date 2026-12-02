package dev.irmahs.leaderboard.team;

import dev.irmahs.leaderboard.security.RateLimit;
import java.time.Duration;
import org.springframework.stereotype.Component;

/**
 * At most 10 code lookups per minute from one address, which makes guessing codes pointless. Kept
 * in memory only; a restart forgets it.
 */
@Component
class CodeLookupLimit extends RateLimit {

    static final int PER_MINUTE = 10;

    CodeLookupLimit() {
        super(PER_MINUTE, Duration.ofMinutes(1));
    }
}
