package com.example.ratelimiter.service;

import com.example.ratelimiter.algorithm.Decision;
import com.example.ratelimiter.algorithm.RateLimiter;
import com.example.ratelimiter.config.RateLimitProperties;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class RateLimitService {

    // Records as keys: "a:b" + "c" and "a" + "b:c" can never collide the way joined strings can.
    private record UserKey(String tenantId, String userId, String path) {}

    private final RateLimitProperties properties;
    private final Clock clock;
    private final Map<String, RateLimiter> tenants = new ConcurrentHashMap<>();
    private final Map<UserKey, RateLimiter> users = new ConcurrentHashMap<>();

    public RateLimitService(RateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public Decision check(String tenantId, String userId, String path) {
        RateLimiter tenant = tenants.computeIfAbsent(tenantId,
                id -> create(properties.tenantLimit(id), clock.millis()));

        // Every user key belongs to exactly one tenant. Its lock covers both checks and both charges.
        synchronized (tenant) {
            long now = clock.millis();
            RateLimiter user = users.computeIfAbsent(new UserKey(tenantId, userId, path),
                    key -> create(properties.userLimit(key.path()), now));

            long wait = Math.max(user.retryAfterMillis(now), tenant.retryAfterMillis(now));
            if (wait > 0) {
                return Decision.block(wait);
            }

            Decision userCharge = user.tryAcquire(now);
            Decision tenantCharge = tenant.tryAcquire(now);
            return Decision.allow(Math.min(userCharge.remaining(), tenantCharge.remaining()));
        }
    }

    private RateLimiter create(int limit, long now) {
        return properties.algorithm().create(limit, properties.window().toMillis(), now);
    }
}
