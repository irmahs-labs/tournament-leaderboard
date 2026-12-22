package dev.irmahs.leaderboard.presence;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * How many pages of the site are open right now: one stream per open page, held in memory and
 * never stored. There is no cookie and no record of visitors: only the address each open page
 * comes from, while it's open, so one address can't use up every stream.
 *
 * <p>A new page gets the count straight away. The other pages get the new count at most once a
 * second, so many pages opening together cost one message each rather than one per pair; and
 * every 25 seconds anyway, which keeps idle streams open through Cloudflare and drops the ones
 * whose page has closed.
 */
@Component
public class OnlineCount {

    /** Above this many open streams, new pages get no count rather than holding more memory. */
    static final int MAX_STREAMS = 5_000;

    /** Enough for a whole venue behind one address, too few for one person to use them all up. */
    static final int MAX_PER_ADDRESS = 200;

    static final String EVENT = "online";

    /** Each open stream, with the address it goes to. */
    private final Map<SseEmitter, String> streams = new ConcurrentHashMap<>();

    private final AtomicBoolean changed = new AtomicBoolean();

    /**
     * A new open page: its stream, which receives the count straight away.
     *
     * @param address the visitor's, from {@link dev.irmahs.leaderboard.security.ClientAddress}
     * @param timeoutMillis how long before the stream closes; the browser then opens another
     * @throws ResponseStatusException 503 when {@link #MAX_STREAMS} are already open, 429 when
     *     {@link #MAX_PER_ADDRESS} are from this address
     */
    public SseEmitter join(String address, long timeoutMillis) {
        if (streams.size() >= MAX_STREAMS) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Too many open pages");
        }
        if (Collections.frequency(streams.values(), address) >= MAX_PER_ADDRESS) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many open pages from this address");
        }
        SseEmitter stream = new SseEmitter(timeoutMillis);
        stream.onCompletion(() -> leave(stream));
        stream.onTimeout(stream::complete);
        stream.onError(error -> leave(stream));
        streams.put(stream, address);
        changed.set(true);
        send(stream, streams.size());
        return stream;
    }

    public int count() {
        return streams.size();
    }

    /** Sends the count to every open page if it changed since the last time. */
    @Scheduled(fixedDelay = 1_000)
    public void sendChanges() {
        if (changed.getAndSet(false)) {
            sendToAll();
        }
    }

    /** Sends the count to every open page; a stream that can't take it is dropped. */
    @Scheduled(fixedRate = 25_000, initialDelay = 25_000)
    public void sendToAll() {
        int count = streams.size();
        for (SseEmitter stream : streams.keySet()) {
            send(stream, count);
        }
    }

    /**
     * The app is stopping, during a deploy: ends every stream first, so the graceful shutdown
     * doesn't wait for them. The pages reopen theirs on the new app straight away.
     */
    @EventListener(ContextClosedEvent.class)
    public void closeAll() {
        List<SseEmitter> open = List.copyOf(streams.keySet());
        streams.keySet().removeAll(open);
        for (SseEmitter stream : open) {
            try {
                stream.complete();
            } catch (IllegalStateException alreadyClosed) {
                // Nothing left to end.
            }
        }
    }

    private void send(SseEmitter stream, int count) {
        try {
            stream.send(SseEmitter.event().name(EVENT).data(count));
        } catch (IOException | IllegalStateException closed) {
            // The page went away: forget it; the next round sends the new count.
            if (streams.remove(stream) != null) {
                changed.set(true);
            }
        }
    }

    private void leave(SseEmitter stream) {
        if (streams.remove(stream) != null) {
            changed.set(true);
        }
    }
}
