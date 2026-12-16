package com.rajkumar.shoe;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class RateLimitService {
    private static final int MAX_BUCKETS = 50_000;
    private static final long CLEANUP_INTERVAL_MS = 60_000;

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanup = new AtomicLong();

    public long tryAcquire(String key, int limit, Duration duration) {
        if (key == null || key.isBlank() || limit < 1 || duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException("Rate-limit key, limit, and duration must be valid.");
        }

        long now = System.currentTimeMillis();
        long durationMs = Math.max(1, duration.toMillis());
        if (!windows.containsKey(key) && windows.size() >= MAX_BUCKETS) {
            cleanup(now, true);
            if (windows.size() >= MAX_BUCKETS) {
                evictOldWindows();
            }
        }

        AtomicLong retryAfterSeconds = new AtomicLong();
        windows.compute(key, (ignored, current) -> {
            Window window = current == null || now - current.startedAt >= durationMs
                ? new Window(now, durationMs, 0)
                : current;
            int requests = window.requests + 1;
            if (requests > limit) {
                long remainingMs = window.startedAt + durationMs - now;
                retryAfterSeconds.set(Math.max(1, (remainingMs + 999) / 1000));
            }
            return new Window(window.startedAt, durationMs, requests);
        });

        cleanup(now, false);
        return retryAfterSeconds.get();
    }

    private void cleanup(long now, boolean force) {
        long previous = lastCleanup.get();
        if (!force && (windows.size() < 1_000 || now - previous < CLEANUP_INTERVAL_MS)) {
            return;
        }
        if (lastCleanup.compareAndSet(previous, now)) {
            windows.entrySet().removeIf(entry ->
                now - entry.getValue().startedAt >= entry.getValue().durationMs);
        }
    }

    private void evictOldWindows() {
        int target = MAX_BUCKETS / 20;
        int removed = 0;
        for (var entry : windows.entrySet()) {
            if (windows.remove(entry.getKey(), entry.getValue()) && ++removed >= target) {
                return;
            }
        }
    }

    private record Window(long startedAt, long durationMs, int requests) {}
}
