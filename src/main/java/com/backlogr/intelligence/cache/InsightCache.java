package com.backlogr.intelligence.cache;

import io.quarkus.arc.InjectableInstance;
import io.quarkus.redis.client.RedisClientName;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.value.ValueCommands;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.Optional;

@ApplicationScoped
public class InsightCache {

    private static final Logger LOG = Logger.getLogger(InsightCache.class);

    @Inject
    @RedisClientName("insights")
    InjectableInstance<RedisDataSource> redis;

    @ConfigProperty(name = "insight-cache.enabled", defaultValue = "false")
    boolean enabled;

    @ConfigProperty(name = "insight-cache.ttl-seconds", defaultValue = "86400")
    long ttlSeconds;

    public <T> Optional<T> get(String operation, String key, Class<T> valueType) {
        if (!enabled) return Optional.empty();
        try {
            T value = read(key, valueType);
            LOG.infof(
                    "insight_cache_read operation=%s outcome=%s fingerprint=%s",
                    operation, value == null ? "miss" : "hit", fingerprintPrefix(key));
            return Optional.ofNullable(value);
        } catch (RuntimeException exception) {
            LOG.warnf(
                    "insight_cache_read operation=%s outcome=failure fingerprint=%s failure=%s",
                    operation, fingerprintPrefix(key), exception.getClass().getSimpleName());
            LOG.debug("Insight cache read failure", exception);
            return Optional.empty();
        }
    }

    public <T> void put(String operation, String key, T value, Class<T> valueType) {
        if (!enabled || value == null) return;
        try {
            write(key, value, valueType, ttlSeconds);
            LOG.infof(
                    "insight_cache_write operation=%s outcome=success fingerprint=%s ttl_seconds=%d",
                    operation, fingerprintPrefix(key), ttlSeconds);
        } catch (RuntimeException exception) {
            LOG.warnf(
                    "insight_cache_write operation=%s outcome=failure fingerprint=%s failure=%s",
                    operation, fingerprintPrefix(key), exception.getClass().getSimpleName());
            LOG.debug("Insight cache write failure", exception);
        }
    }

    public void recordBypass(String operation, String key) {
        if (!enabled) return;
        LOG.infof(
                "insight_cache_read operation=%s outcome=bypass fingerprint=%s",
                operation, fingerprintPrefix(key));
    }

    protected <T> T read(String key, Class<T> valueType) {
        ValueCommands<String, T> values = redis.getActive().value(valueType);
        return values.get(key);
    }

    protected <T> void write(String key, T value, Class<T> valueType, long ttl) {
        redis.getActive().value(valueType).setex(key, ttl, value);
    }

    private static String fingerprintPrefix(String key) {
        int separator = key.lastIndexOf(':');
        String fingerprint = separator < 0 ? key : key.substring(separator + 1);
        return fingerprint.substring(0, Math.min(12, fingerprint.length()));
    }
}
