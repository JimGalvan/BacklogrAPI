package com.backlogr.intelligence.cache;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InsightCacheTest {

    @Test
    void returnsCachedValuesAndAppliesConfiguredTtl() {
        RecordingCache cache = new RecordingCache();
        cache.enabled = true;
        cache.ttlSeconds = 123;
        cache.stored = "cached";

        assertEquals(Optional.of("cached"), cache.get("refinement", "key:abc", String.class));
        cache.put("refinement", "key:abc", "fresh", String.class);

        assertEquals("fresh", cache.stored);
        assertEquals(123, cache.recordedTtl);
    }

    @Test
    void failsOpenWhenRedisIsUnavailable() {
        RecordingCache cache = new RecordingCache();
        cache.enabled = true;
        cache.fail = true;

        assertTrue(cache.get("refinement", "key:abc", String.class).isEmpty());
        assertDoesNotThrow(() -> cache.put("refinement", "key:abc", "fresh", String.class));
    }

    private static final class RecordingCache extends InsightCache {
        private Object stored;
        private long recordedTtl;
        private boolean fail;

        @Override
        protected <T> T read(String key, Class<T> valueType) {
            if (fail) throw new IllegalStateException("Redis unavailable");
            return valueType.cast(stored);
        }

        @Override
        protected <T> void write(String key, T value, Class<T> valueType, long ttl) {
            if (fail) throw new IllegalStateException("Redis unavailable");
            stored = value;
            recordedTtl = ttl;
        }
    }
}
