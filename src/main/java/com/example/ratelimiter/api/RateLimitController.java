package com.example.ratelimiter.api;

import com.example.ratelimiter.algorithm.Decision;
import com.example.ratelimiter.service.RateLimitService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rate-limit")
public class RateLimitController {

    private final RateLimitService service;

    public RateLimitController(RateLimitService service) {
        this.service = service;
    }

    @PostMapping("/check")
    public ResponseEntity<Decision> check(@Valid @RequestBody CheckRequest request) {
        Decision decision = service.check(request.tenantId(), request.userId(), request.path());
        if (decision.allowed()) {
            return ResponseEntity.ok(decision);
        }
        // Retry-After is in whole seconds, so round up.
        long seconds = Math.ceilDiv(decision.retryAfterMillis(), 1000L);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                .body(decision);
    }
}
