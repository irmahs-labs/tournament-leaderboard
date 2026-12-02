package dev.irmahs.leaderboard.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * At most so many requests per address in a sliding window. Kept in memory only: a restart, or a
 * deploy, forgets it, which is fine for slowing down abuse.
 */
public class RateLimit {

    /** Beyond this many addresses, the oldest entries are dropped, so memory stays small. */
    private static final int MAX_ADDRESSES = 10_000;

    private final int limit;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> requests = new HashMap<>();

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
        Instant since = now.minus(window);
        if (requests.size() >= MAX_ADDRESSES) {
            requests.values()
                    .removeIf(times -> times.isEmpty() || !times.peekLast().isAfter(since));
            if (requests.size() >= MAX_ADDRESSES) {
                requests.clear();
            }
        }
        Deque<Instant> times = requests.computeIfAbsent(address, key -> new ArrayDeque<>());
        while (!times.isEmpty() && !times.peekFirst().isAfter(since)) {
            times.pollFirst();
        }
        if (times.size() >= limit) {
            return false;
        }
        times.addLast(now);
        return true;
    }
}
