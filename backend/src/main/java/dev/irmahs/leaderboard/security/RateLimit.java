package dev.irmahs.leaderboard.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * At most so many requests per address in each window, which starts with the address's first
 * request. Kept in memory only: a restart, or a deploy, forgets it, which is fine for slowing down
 * abuse.
 */
public class RateLimit {

    /** Beyond this many addresses, the finished windows are dropped, so memory stays small. */
    private static final int MAX_ADDRESSES = 10_000;

    private final int limit;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Count> counts = new HashMap<>();

    public RateLimit(int limit, Duration window) {
        this(limit, window, Clock.systemUTC());
    }

    RateLimit(int limit, Duration window, Clock clock) {
        this.limit = limit;
        this.window = window;
        this.clock = clock;
    }

    /** Counts one request from this address; false when it's over the limit. */
    public synchronized boolean allow(String address) {
        Instant now = clock.instant();
        if (counts.size() >= MAX_ADDRESSES) {
            counts.values().removeIf(count -> count.isOver(now));
            if (counts.size() >= MAX_ADDRESSES) {
                counts.clear();
            }
        }
        Count count = counts.get(address);
        count = count == null || count.isOver(now)
                ? new Count(now.plus(window), 1)
                : new Count(count.end(), count.requests() + 1);
        counts.put(address, count);
        return count.requests() <= limit;
    }

    /** How many requests an address made in its window, and when that window ends. */
    private record Count(Instant end, int requests) {

        boolean isOver(Instant now) {
            return !now.isBefore(end);
        }
    }
}
