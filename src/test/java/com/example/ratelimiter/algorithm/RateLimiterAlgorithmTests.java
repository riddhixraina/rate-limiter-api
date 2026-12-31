package com.example.ratelimiter.algorithm;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RateLimiterAlgorithmTests {

    private static int allowed(RateLimiter limiter, int requests, long now) {
        int allowed = 0;
        for (int i = 0; i < requests; i++) {
            if (limiter.tryAcquire(now).allowed()) allowed++;
        }
        return allowed;
    }

    @ParameterizedTest
    @EnumSource(Algorithm.class)
    void allowsUpToTheLimitThenBlocks(Algorithm algorithm) {
        assertThat(allowed(algorithm.create(10, 1000, 0), 12, 0)).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(Algorithm.class)
    void allowsAgainAfterAFullWindow(Algorithm algorithm) {
        RateLimiter limiter = algorithm.create(10, 1000, 0);
        allowed(limiter, 10, 0);
        assertThat(allowed(limiter, 12, 1000)).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(Algorithm.class)
    void retryAfterIsLongEnough(Algorithm algorithm) {
        RateLimiter limiter = algorithm.create(3, 1000, 0);
        allowed(limiter, 3, 0);
        Decision blocked = limiter.tryAcquire(100);
        assertThat(blocked.allowed()).isFalse();
        assertThat(limiter.tryAcquire(100 + blocked.retryAfterMillis()).allowed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(Algorithm.class)
    void neverExceedsTheLimitUnderConcurrency(Algorithm algorithm) throws Exception {
        RateLimiter limiter = algorithm.create(100, 1000, 0);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        int total = 0;
        try (var pool = Executors.newFixedThreadPool(16)) {
            for (int i = 0; i < 16; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return allowed(limiter, 1000, 0);
                }));
            }
            start.countDown();
            for (Future<Integer> result : results) total += result.get();
        }
        assertThat(total).isEqualTo(100);
    }

    @Test
    void tokenBucketRefillsGradually() {
        RateLimiter limiter = Algorithm.TOKEN_BUCKET.create(10, 1000, 0);
        allowed(limiter, 10, 0);
        assertThat(allowed(limiter, 10, 500)).isEqualTo(5);
    }

    @Test
    void tokenBucketIgnoresAClockThatGoesBackwards() {
        RateLimiter limiter = Algorithm.TOKEN_BUCKET.create(10, 1000, 5000);
        allowed(limiter, 10, 5000);
        assertThat(allowed(limiter, 10, 1000)).isZero();
        assertThat(allowed(limiter, 10, 5000)).isZero();
    }

    @Test
    void fixedWindowAllowsADoubleBurstAtTheEdgeButSlidingWindowDoesNot() {
        RateLimiter fixed = Algorithm.FIXED_WINDOW.create(10, 1000, 0);
        RateLimiter sliding = Algorithm.SLIDING_WINDOW_LOG.create(10, 1000, 0);
        assertThat(allowed(fixed, 10, 999) + allowed(fixed, 10, 1000)).isEqualTo(20);
        assertThat(allowed(sliding, 10, 999) + allowed(sliding, 10, 1000)).isEqualTo(10);
    }
}
