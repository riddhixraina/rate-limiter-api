package com.example.ratelimiter.algorithm;

/** Counts requests in back-to-back windows. Cheap, but allows a double burst at a window edge. */
public class FixedWindow implements RateLimiter {

    private final int limit;
    private final long windowMillis;
    private long windowStartMillis;
    private int count;

    public FixedWindow(int limit, long windowMillis, long nowMillis) {
        this.limit = limit;
        this.windowMillis = windowMillis;
        this.windowStartMillis = nowMillis;
    }

    @Override
    public synchronized long retryAfterMillis(long nowMillis) {
        if (nowMillis - windowStartMillis >= windowMillis) {
            windowStartMillis = nowMillis;
            count = 0;
        }
        return count < limit ? 0 : windowStartMillis + windowMillis - nowMillis;
    }

    @Override
    public synchronized Decision tryAcquire(long nowMillis) {
        long wait = retryAfterMillis(nowMillis);
        if (wait > 0) {
            return Decision.block(wait);
        }
        count++;
        return Decision.allow(limit - count);
    }
}
