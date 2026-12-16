package com.keshav.ratelimiter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitService {
    public record Decision(String key, boolean allowed, int limit, long windowSeconds,
                           int remaining, long retryAfterMillis) {}

    private static final class Bucket {
        final int limit; final long windowSeconds; final double refillPerMillis;
        double tokens; long lastRefillMillis;
        Bucket(int limit, long windowSeconds, long now) {
            this.limit = limit; this.windowSeconds = windowSeconds;
            this.refillPerMillis = (double) limit / (windowSeconds * 1000.0);
            this.tokens = limit; this.lastRefillMillis = now;
        }
        synchronized Decision tryAcquire(String key, long now) {
            double elapsed = Math.max(0, now - lastRefillMillis);
            tokens = Math.min(limit, tokens + elapsed * refillPerMillis);
            lastRefillMillis = now;
            if (tokens >= 1.0) {
                tokens -= 1.0;
                return new Decision(key, true, limit, windowSeconds, (int) Math.floor(tokens), 0);
            }
            long retry = (long) Math.ceil((1.0 - tokens) / refillPerMillis);
            return new Decision(key, false, limit, windowSeconds, 0, retry);
        }
        synchronized Decision status(String key, long now) {
            double elapsed = Math.max(0, now - lastRefillMillis);
            double available = Math.min(limit, tokens + elapsed * refillPerMillis);
            long retry = available >= 1.0 ? 0 : (long) Math.ceil((1.0 - available) / refillPerMillis);
            return new Decision(key, available >= 1.0, limit, windowSeconds, (int) Math.floor(available), retry);
        }
    }

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final int defaultLimit; private final long defaultWindowSeconds;

    public RateLimitService(@Value("${rate-limit.default-limit:5}") int defaultLimit,
                            @Value("${rate-limit.default-window-seconds:60}") long defaultWindowSeconds) {
        this.defaultLimit = defaultLimit; this.defaultWindowSeconds = defaultWindowSeconds;
    }

    public Decision check(String key, Integer limit, Long windowSeconds) {
        return checkAt(key, limit, windowSeconds, System.currentTimeMillis());
    }

    Decision checkAt(String key, Integer limit, Long windowSeconds, long now) {
        int effectiveLimit = limit == null ? defaultLimit : limit;
        long effectiveWindow = windowSeconds == null ? defaultWindowSeconds : windowSeconds;
        if (effectiveLimit < 1) throw new IllegalArgumentException("limit must be at least 1");
        if (effectiveWindow < 1) throw new IllegalArgumentException("windowSeconds must be at least 1");
        Bucket bucket = buckets.compute(key, (k, existing) ->
            existing != null && existing.limit == effectiveLimit && existing.windowSeconds == effectiveWindow
                ? existing : new Bucket(effectiveLimit, effectiveWindow, now));
        return bucket.tryAcquire(key, now);
    }

    public Decision status(String key) {
        Bucket bucket = buckets.get(key);
        if (bucket == null) return new Decision(key, true, defaultLimit, defaultWindowSeconds, defaultLimit, 0);
        return bucket.status(key, System.currentTimeMillis());
    }

    public boolean reset(String key) { return buckets.remove(key) != null; }
    public int trackedKeys() { return buckets.size(); }
}
