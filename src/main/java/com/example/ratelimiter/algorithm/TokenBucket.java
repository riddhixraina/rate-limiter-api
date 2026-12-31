package com.example.ratelimiter.algorithm;

/** Starts full, refills at a steady rate, and allows short bursts up to its capacity. */
public class TokenBucket implements RateLimiter {

    private final int capacity;
    private final double refillPerMilli;
    private double tokens;
    private long lastRefillMillis;

    public TokenBucket(int limit, long windowMillis, long nowMillis) {
        this.capacity = limit;
        this.refillPerMilli = (double) limit / windowMillis;
        this.tokens = limit;
        this.lastRefillMillis = nowMillis;
    }

    @Override
    public synchronized long retryAfterMillis(long nowMillis) {
        refill(nowMillis);
        return tokens >= 1 ? 0 : (long) Math.ceil((1 - tokens) / refillPerMilli);
    }

    @Override
    public synchronized Decision tryAcquire(long nowMillis) {
        long wait = retryAfterMillis(nowMillis);
        if (wait > 0) {
            return Decision.block(wait);
        }
        tokens -= 1;
        return Decision.allow((int) tokens);
    }

    private void refill(long nowMillis) {
        // Clocks can step backwards. Never refill for time that has already been counted.
        if (nowMillis <= lastRefillMillis) {
            return;
        }
        tokens = Math.min(capacity, tokens + (nowMillis - lastRefillMillis) * refillPerMilli);
        lastRefillMillis = nowMillis;
    }
}
