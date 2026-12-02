package com.portfolio.cacheengine.web;

public record CacheValueResponse(
        String key,
        String value,
        Long ttlSeconds
) {}
