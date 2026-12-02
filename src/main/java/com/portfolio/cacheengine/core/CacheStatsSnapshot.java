package com.portfolio.cacheengine.core;

public record CacheStatsSnapshot(
        long hits,
        long misses,
        long evictions,
        long expirations,
        int currentSize,
        int maxEntries,
        double hitRatio
) {}
