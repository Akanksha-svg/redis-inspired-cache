package com.portfolio.cacheengine.core;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Component
public class CacheStore {

    private final int maxEntries;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    // Access-ordered LinkedHashMap (true => least-recently-used at head, most-recently-used at tail)
    private final LinkedHashMap<String, CacheEntry> store;

    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();
    private final AtomicLong evictions = new AtomicLong();
    private final AtomicLong expirations = new AtomicLong();

    public CacheStore(@Value("${cache.max-entries:1000}") int maxEntries) {
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("cache.max-entries must be greater than 0");
        }
        this.maxEntries = maxEntries;
        this.store = new LinkedHashMap<>(64, 0.75f, true);
    }

    public void setString(String key, String value, Long ttlSeconds) {
        lock.writeLock().lock();
        try {
            ensureCapacityForNewKey(key);
            store.put(key, CacheEntry.ofString(value, ttlSeconds));
        } finally {
            lock.writeLock().unlock();
        }
    }

    public Optional<String> getString(String key) {
        lock.writeLock().lock();
        try {
            CacheEntry entry = getActiveEntryLocked(key);
            if (entry == null) {
                misses.incrementAndGet();
                return Optional.empty();
            }
            if (entry.getType() != CacheEntry.EntryType.STRING) {
                throw new IllegalStateException("WRONGTYPE Operation against a key holding the wrong kind of value");
            }
            hits.incrementAndGet();
            return Optional.ofNullable(entry.getStringValue());
        } finally {
            lock.writeLock().unlock();
        }
    }

    public boolean delete(String key) {
        lock.writeLock().lock();
        try {
            return store.remove(key) != null;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public boolean expire(String key, long ttlSeconds) {
        lock.writeLock().lock();
        try {
            CacheEntry entry = getActiveEntryLocked(key);
            if (entry == null) {
                return false;
            }
            entry.setExpiresAt(ttlSeconds > 0 ? Instant.now().plusSeconds(ttlSeconds) : null);
            return true;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public Optional<Long> ttlSeconds(String key) {
        lock.writeLock().lock();
        try {
            CacheEntry entry = getActiveEntryLocked(key);
            if (entry == null) {
                return Optional.empty();
            }
            return Optional.ofNullable(entry.remainingTtlSeconds(Instant.now()));
        } finally {
            lock.writeLock().unlock();
        }
    }

    public long incrementBy(String key, long delta) {
        lock.writeLock().lock();
        try {
            CacheEntry entry = getActiveEntryLocked(key);
            long current = 0L;
            Long existingTtl = null;

            if (entry != null) {
                if (entry.getType() != CacheEntry.EntryType.STRING) {
                    throw new IllegalStateException("WRONGTYPE Operation against a key holding the wrong kind of value");
                }
                Long rem = entry.remainingTtlSeconds(Instant.now());
                if (rem != null && rem > 0) {
                    existingTtl = rem;
                }
                try {
                    current = Long.parseLong(entry.getStringValue());
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Value is not an integer or out of range for key: " + key);
                }
            } else {
                ensureCapacityForNewKey(key);
            }

            long updated = current + delta;
            store.put(key, CacheEntry.ofString(Long.toString(updated), existingTtl));
            return updated;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void hset(String key, String field, String value, Long ttlSeconds) {
        lock.writeLock().lock();
        try {
            CacheEntry entry = getActiveEntryLocked(key);
            if (entry == null) {
                ensureCapacityForNewKey(key);
                entry = CacheEntry.ofHash(ttlSeconds);
                store.put(key, entry);
            } else if (entry.getType() != CacheEntry.EntryType.HASH) {
                throw new IllegalStateException("WRONGTYPE Operation against a key holding the wrong kind of value");
            } else if (ttlSeconds != null && ttlSeconds > 0) {
                entry.setExpiresAt(Instant.now().plusSeconds(ttlSeconds));
            }
            entry.getHashValue().put(field, value);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public Optional<String> hget(String key, String field) {
        lock.writeLock().lock();
        try {
            CacheEntry entry = getActiveEntryLocked(key);
            if (entry == null) {
                misses.incrementAndGet();
                return Optional.empty();
            }
            if (entry.getType() != CacheEntry.EntryType.HASH) {
                throw new IllegalStateException("WRONGTYPE Operation against a key holding the wrong kind of value");
            }
            String val = entry.getHashValue().get(field);
            if (val == null) {
                misses.incrementAndGet();
                return Optional.empty();
            }
            hits.incrementAndGet();
            return Optional.of(val);
        } finally {
            lock.writeLock().unlock();
        }
    }

    // Active background sweep for expired keys
    @Scheduled(fixedDelayString = "${cache.cleanup-interval-ms:5000}")
    public void purgeExpiredKeys() {
        lock.writeLock().lock();
        try {
            Instant now = Instant.now();
            Iterator<Map.Entry<String, CacheEntry>> it = store.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, CacheEntry> e = it.next();
                if (e.getValue().isExpired(now)) {
                    it.remove();
                    expirations.incrementAndGet();
                }
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    public CacheStatsSnapshot stats() {
        lock.readLock().lock();
        try {
            long h = hits.get();
            long m = misses.get();
            long total = h + m;
            double ratio = total == 0 ? 0.0 : (double) h / total;
            return new CacheStatsSnapshot(
                    h,
                    m,
                    evictions.get(),
                    expirations.get(),
                    store.size(),
                    maxEntries,
                    ratio
            );
        } finally {
            lock.readLock().unlock();
        }
    }

    // Lazy expiration + LRU recency promotion (must be called while holding writeLock)
    private CacheEntry getActiveEntryLocked(String key) {
        CacheEntry entry = store.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.isExpired(Instant.now())) {
            store.remove(key);
            expirations.incrementAndGet();
            return null;
        }
        // Touch via get(..., accessOrder=true) to mark as most-recently-used
        return store.get(key);
    }

    // Evicts least-recently-used entries if capacity is reached (must be called while holding writeLock)
    private void ensureCapacityForNewKey(String incomingKey) {
        if (store.containsKey(incomingKey)) {
            return;
        }
        // First clean any already-expired head entries
        Instant now = Instant.now();
        while (!store.isEmpty() && store.size() >= maxEntries) {
            Map.Entry<String, CacheEntry> eldest = store.entrySet().iterator().next();
            if (eldest.getValue().isExpired(now)) {
                store.remove(eldest.getKey());
                expirations.incrementAndGet();
            } else {
                store.remove(eldest.getKey());
                evictions.incrementAndGet();
            }
        }
    }
}
