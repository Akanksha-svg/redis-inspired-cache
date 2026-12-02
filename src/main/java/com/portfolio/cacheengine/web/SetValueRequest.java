package com.portfolio.cacheengine.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record SetValueRequest(
        @NotBlank String value,
        @Positive Long ttlSeconds
) {}
