package com.example.ratelimiter.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.ratelimiter.algorithm.Algorithm;
import com.example.ratelimiter.algorithm.Decision;
import com.example.ratelimiter.config.RateLimitProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RateLimitServiceTests {

    private static RateLimitService service(int tenantLimit, int userLimit) {
        return service(Algorithm.TOKEN_BUCKET, tenantLimit, userLimit);
    }

    private static RateLimitService service(Algorithm algorithm, int tenantLimit, int userLimit) {
        var properties = new RateLimitProperties(algorithm, Duration.ofMinutes(1),
                tenantLimit, userLimit, Map.of("big", 100), Map.of("/login", 2, "/home", 50));
        return new RateLimitService(properties, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
    }

    private static int allowed(RateLimitService service, int requests, String tenant, String user, String path) {
        int allowed = 0;
        for (int i = 0; i < requests; i++) {
            if (service.check(tenant, user, path).allowed()) allowed++;
        }
        return allowed;
    }

    @Test
    void usersAndPathsHaveSeparateLimits() {
        var service = service(100, 5);
        assertThat(allowed(service, 10, "t", "ana", "/a")).isEqualTo(5);
        assertThat(allowed(service, 10, "t", "ben", "/a")).isEqualTo(5);
        assertThat(allowed(service, 10, "t", "ana", "/b")).isEqualTo(5);
    }

    @Test
    void aPathCanLowerTheUserLimitButNotRaiseIt() {
        var service = service(100, 5);
        assertThat(allowed(service, 10, "t", "ana", "/login")).isEqualTo(2);
        assertThat(allowed(service, 10, "t", "ana", "/home")).isEqualTo(5);
    }

    @Test
    void aTenantLimitIsSharedByItsUsers() {
        var service = service(7, 5);
        assertThat(allowed(service, 5, "t", "ana", "/a")).isEqualTo(5);
        assertThat(allowed(service, 5, "t", "ben", "/a")).isEqualTo(2);
        assertThat(allowed(service, 5, "other", "ana", "/a")).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(Algorithm.class)
    void aUserOverTheirLimitDoesNotUseUpTheTenantQuota(Algorithm algorithm) {
        var service = service(algorithm, 10, 5);
        assertThat(allowed(service, 1000, "t", "spammer", "/a")).isEqualTo(5);
        assertThat(allowed(service, 5, "t", "ana", "/a")).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(Algorithm.class)
    void tenantRejectionPreservesTheUsersQuotaUntilRetry(Algorithm algorithm) {
        var clock = mock(Clock.class);
        var properties = new RateLimitProperties(algorithm, Duration.ofMinutes(1),
                2, 5, Map.of(), Map.of("/login", 1));
        var service = new RateLimitService(properties, clock);
        when(clock.millis()).thenReturn(0L);
        assertThat(allowed(service, 2, "t", "ben", "/home")).isEqualTo(2);

        // Stagger the user's first attempt so its own window would expire after the tenant's.
        when(clock.millis()).thenReturn(15_000L);
        Decision denied = service.check("t", "ana", "/login");
        assertThat(denied).isEqualTo(Decision.block(algorithm == Algorithm.TOKEN_BUCKET ? 15_000 : 45_000));

        when(clock.millis()).thenReturn(15_000L + denied.retryAfterMillis());
        assertThat(service.check("t", "ana", "/login")).isEqualTo(Decision.allow(0));
    }

    @ParameterizedTest
    @EnumSource(Algorithm.class)
    void retryWaitsForBothQuotasWhenBothAreEmpty(Algorithm algorithm) {
        var clock = mock(Clock.class);
        var properties = new RateLimitProperties(algorithm, Duration.ofMinutes(1),
                2, 1, Map.of(), Map.of());
        var service = new RateLimitService(properties, clock);
        when(clock.millis()).thenReturn(0L);
        assertThat(service.check("t", "ben", "/a").allowed()).isTrue();
        when(clock.millis()).thenReturn(15_000L);
        assertThat(service.check("t", "ana", "/a").allowed()).isTrue();

        // The tenant recovers before Ana does.
        assertThat(service.check("t", "ana", "/a")).isEqualTo(Decision.block(60_000));
        when(clock.millis()).thenReturn(75_000L);
        assertThat(service.check("t", "ana", "/a").allowed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(Algorithm.class)
    void concurrentRequestsRespectBothQuotas(Algorithm algorithm) throws Exception {
        var service = service(algorithm, 17, 5);
        int[] perUser = new int[8];
        int workers = perUser.length * 2;
        var start = new CyclicBarrier(workers);
        var results = new ArrayList<Future<Integer>>();
        try (var pool = Executors.newFixedThreadPool(workers)) {
            for (int i = 0; i < workers; i++) {
                String user = "user" + (i % perUser.length);
                results.add(pool.submit(() -> {
                    start.await();
                    return allowed(service, 100, "t", user, "/a");
                }));
            }
            for (int i = 0; i < workers; i++) {
                perUser[i % perUser.length] += results.get(i).get();
            }
        }
        int total = 0;
        for (int count : perUser) {
            assertThat(count).isLessThanOrEqualTo(5);
            total += count;
        }
        assertThat(total).isEqualTo(17);
    }

    @Test
    void similarIdsDoNotShareALimit() {
        var service = service(100, 1);
        assertThat(service.check("a:b", "c", "/x").allowed()).isTrue();
        assertThat(service.check("a", "b:c", "/x").allowed()).isTrue();
    }
}
