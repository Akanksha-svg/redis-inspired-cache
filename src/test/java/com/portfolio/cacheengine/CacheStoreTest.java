package com.portfolio.cacheengine;

import com.portfolio.cacheengine.core.CacheStore;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

class CacheStoreTest {

    @Test
    void shouldEvictLeastRecentlyUsedKeyWhenCapacityExceeded() {
        CacheStore cache = new CacheStore(2);
        cache.setString("k1", "v1", null);
        cache.setString("k2", "v2", null);

        // Touch k1 so k2 becomes the least recently used
        assertThat(cache.getString("k1")).contains("v1");

        // Adding k3 should evict k2
        cache.setString("k3", "v3", null);

        assertThat(cache.getString("k2")).isEmpty();
        assertThat(cache.getString("k1")).contains("v1");
        assertThat(cache.getString("k3")).contains("v3");
        assertThat(cache.stats().evictions()).isEqualTo(1);
    }

    @Test
    void shouldExpireKeyAfterTtl() throws InterruptedException {
        CacheStore cache = new CacheStore(10);
        cache.setString("temp", "value", 1L);

        assertThat(cache.getString("temp")).contains("value");
        Thread.sleep(1150L);
        assertThat(cache.getString("temp")).isEmpty();
        assertThat(cache.stats().expirations()).isEqualTo(1);
    }

    @Test
    void shouldAtomicallyIncrementUnderConcurrentThreads() throws InterruptedException {
        CacheStore cache = new CacheStore(10);
        int threads = 40;
        int incrementsPerThread = 25;

        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < threads; i++) {
                executor.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        for (int j = 0; j < incrementsPerThread; j++) {
                            cache.incrementBy("hits", 1L);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            ready.await();
            start.countDown();
            done.await();
        }

        assertThat(cache.getString("hits")).contains("1000");
    }
}
