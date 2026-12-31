package com.example.ratelimiter.config;

import com.example.ratelimiter.algorithm.Algorithm;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Typed view of the "ratelimiter" section in application.yml. A bad value stops the app at startup. */
@Validated
@ConfigurationProperties("ratelimiter")
public record RateLimitProperties(
        @NotNull Algorithm algorithm,
        @NotNull Duration window,
        @Positive int defaultTenantLimit,
        @Positive int defaultUserLimit,
        Map<String, @Positive Integer> tenantLimits,
        Map<String, @Positive Integer> pathLimits) {

    public RateLimitProperties {
        tenantLimits = tenantLimits == null ? Map.of() : Map.copyOf(tenantLimits);
        pathLimits = pathLimits == null ? Map.of() : Map.copyOf(pathLimits);
        if (window != null && window.toMillis() < 1) {
            throw new IllegalArgumentException("ratelimiter.window must be at least 1ms");
        }
    }

    public int tenantLimit(String tenantId) {
        return tenantLimits.getOrDefault(tenantId, defaultTenantLimit);
    }

    /** A path can only tighten the user limit, never raise it. */
    public int userLimit(String path) {
        return Math.min(defaultUserLimit, pathLimits.getOrDefault(path, defaultUserLimit));
    }
}
