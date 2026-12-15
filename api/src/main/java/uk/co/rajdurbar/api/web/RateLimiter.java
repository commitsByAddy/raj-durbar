package uk.co.rajdurbar.api.web;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding-window limit per key (an IP address). In memory, per task: with one
 * or two API tasks that's enough to stop a script flooding the booking form.
 * WAF can take over if it's ever needed (hld.md 5).
 */
public class RateLimiter {

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();

    public RateLimiter(int maxRequests, Duration window, Clock clock) {
        this.maxRequests = maxRequests;
        this.window = window;
        this.clock = clock;
    }

    /** Records a request and returns whether it's within the limit. */
    public boolean tryAcquire(String key) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(window);
        Deque<Instant> times = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && !times.peekFirst().isAfter(cutoff)) {
                times.pollFirst();
            }
            if (times.size() >= maxRequests) {
                return false;
            }
            times.addLast(now);
            return true;
        }
    }

    /** Forgets a key's requests, e.g. after a successful sign-in. */
    public void reset(String key) {
        hits.remove(key);
    }

    /** Drops keys with no recent requests, so memory doesn't grow forever. */
    public void evictIdle() {
        Instant cutoff = clock.instant().minus(window);
        for (Iterator<Map.Entry<String, Deque<Instant>>> it = hits.entrySet().iterator(); it.hasNext(); ) {
            Deque<Instant> times = it.next().getValue();
            synchronized (times) {
                if (times.isEmpty() || !times.peekLast().isAfter(cutoff)) {
                    it.remove();
                }
            }
        }
    }
}
