package com.example.ratelimiter.algorithm;

/** Picks the implementation from configuration. */
public enum Algorithm {

    TOKEN_BUCKET {
        @Override
        public RateLimiter create(int limit, long windowMillis, long nowMillis) {
            return new TokenBucket(limit, windowMillis, nowMillis);
        }
    },
    FIXED_WINDOW {
        @Override
        public RateLimiter create(int limit, long windowMillis, long nowMillis) {
            return new FixedWindow(limit, windowMillis, nowMillis);
        }
    },
    SLIDING_WINDOW_LOG {
        @Override
        public RateLimiter create(int limit, long windowMillis, long nowMillis) {
            return new SlidingWindowLog(limit, windowMillis);
        }
    };

    public abstract RateLimiter create(int limit, long windowMillis, long nowMillis);
}
