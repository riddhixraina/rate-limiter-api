package com.example.ratelimiter.algorithm;

/** The answer to "may this request go through?" */
public record Decision(boolean allowed, int remaining, long retryAfterMillis) {

    public static Decision allow(int remaining) {
        return new Decision(true, remaining, 0);
    }

    public static Decision block(long retryAfterMillis) {
        return new Decision(false, 0, Math.max(1, retryAfterMillis));
    }
}
