package com.portfolio.cacheengine.core;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CacheEntry {

    public enum EntryType {
        STRING,
        HASH
    }

    private final EntryType type;
    private String stringValue;
    private final Map<String, String> hashValue;
    private volatile Instant expiresAt; // null means no expiration

    private CacheEntry(EntryType type, String stringValue, Map<String, String> hashValue, Instant expiresAt) {
        this.type = type;
        this.stringValue = stringValue;
        this.hashValue = hashValue;
        this.expiresAt = expiresAt;
    }

    public static CacheEntry ofString(String value, Long ttlSeconds) {
        return new CacheEntry(EntryType.STRING, value, null, computeExpiry(ttlSeconds));
    }

    public static CacheEntry ofHash(Long ttlSeconds) {
        return new CacheEntry(EntryType.HASH, null, new ConcurrentHashMap<>(), computeExpiry(ttlSeconds));
    }

    private static Instant computeExpiry(Long ttlSeconds) {
        if (ttlSeconds == null || ttlSeconds <= 0) {
            return null;
        }
        return Instant.now().plusSeconds(ttlSeconds);
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }

    public Long remainingTtlSeconds(Instant now) {
        if (expiresAt == null) {
            return null;
        }
        long seconds = expiresAt.getEpochSecond() - now.getEpochSecond();
        return Math.max(0L, seconds);
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public EntryType getType() {
        return type;
    }

    public String getStringValue() {
        return stringValue;
    }

    public void setStringValue(String stringValue) {
        this.stringValue = stringValue;
    }

    public Map<String, String> getHashValue() {
        return hashValue;
    }
}
