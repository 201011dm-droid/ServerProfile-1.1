package dev.didar.serverprofiles.profile;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Allows one accepted action per player within the interval. */
public final class RateLimiter {
    private final long interval;
    private final Map<UUID, Long> last = new HashMap<>();

    public RateLimiter(long intervalMillis) {
        this.interval = intervalMillis;
    }

    public boolean tryAcquire(UUID id, long nowMillis) {
        Long previous = last.get(id);
        if (previous != null && nowMillis - previous < interval) return false;
        last.put(id, nowMillis);
        return true;
    }

    public void forget(UUID id) {
        last.remove(id);
    }

    public void clear() {
        last.clear();
    }
}
