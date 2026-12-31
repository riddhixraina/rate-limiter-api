package com.example.ratelimiter.algorithm;

/**
 * One limiter guards one key (a tenant, or a user on a path).
 * The caller passes the time in, so tests never have to sleep.
 */
public interface RateLimiter {

    /** Zero if a request can pass now, otherwise its wait. Does not spend quota or reserve a slot. */
    long retryAfterMillis(long nowMillis);

    Decision tryAcquire(long nowMillis);
}
