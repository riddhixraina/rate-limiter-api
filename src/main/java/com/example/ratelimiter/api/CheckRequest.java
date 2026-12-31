package com.example.ratelimiter.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CheckRequest(
        @NotBlank @Size(max = 100) String tenantId,
        @NotBlank @Size(max = 100) String userId,
        @NotBlank @Size(max = 200) String path) {}
