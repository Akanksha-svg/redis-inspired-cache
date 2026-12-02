package com.portfolio.cacheengine.web;

import jakarta.validation.constraints.Positive;

public record ExpireRequest(@Positive long ttlSeconds) {}
