package com.example.ratelimiter.algorithm;

import java.util.ArrayDeque;
import java.util.Deque;

/** Remembers the time of every allowed request. Exact, but memory grows with the limit. */
public class SlidingWindowLog implements RateLimiter {

    private final int limit;
    private final long windowMillis;
    private final Deque<Long> allowedAt = new ArrayDeque<>();

    public SlidingWindowLog(int limit, long windowMillis) {
        this.limit = limit;
        this.windowMillis = windowMillis;
    }

    @Override
    public synchronized long retryAfterMillis(long nowMillis) {
        while (!allowedAt.isEmpty() && nowMillis - allowedAt.peekFirst() >= windowMillis) {
            allowedAt.pollFirst();
        }
        return allowedAt.size() < limit ? 0 : allowedAt.peekFirst() + windowMillis - nowMillis;
    }

    @Override
    public synchronized Decision tryAcquire(long nowMillis) {
        long wait = retryAfterMillis(nowMillis);
        if (wait > 0) {
            return Decision.block(wait);
        }
        allowedAt.addLast(nowMillis);
        return Decision.allow(limit - allowedAt.size());
    }
}
