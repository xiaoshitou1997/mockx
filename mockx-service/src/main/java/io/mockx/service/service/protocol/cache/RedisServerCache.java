package io.mockx.service.service.protocol.cache;

import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.util.CollectionUtils;
import io.mockx.common.util.JsonUtils;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import io.mockx.service.service.protocol.cache.ServerCache;

public class RedisServerCache implements ServerCache {

    private static final String PREFIX = "mockx:cache:";

    private static final long SCAN_BATCH_SIZE = 500;

    private final StringRedisTemplate redis;
    private final long serverId;
    private final int defaultTtlSeconds;

    RedisServerCache(StringRedisTemplate redis, long serverId, int defaultTtlSeconds) {
        this.redis = redis;
        this.serverId = serverId;
        this.defaultTtlSeconds = defaultTtlSeconds;
    }

    static String key(long serverId, String key) {
        return PREFIX + serverId + ":" + key;
    }

    @Override
    public Object get(String key) {
        String json = redis.opsForValue().get(key(serverId, key));
        if (json == null) {
            return null;
        }
        return JsonUtils.readMap(json);
    }

    @Override
    public void put(String key, Object value) {
        put(key, value, defaultTtlSeconds);
    }

    @Override
    public void put(String key, Object value, int ttlSeconds) {
        redis.opsForValue().set(key(serverId, key),
                JsonUtils.write(value), ttlSeconds, TimeUnit.SECONDS);
    }

    @Override
    public void remove(String key) {
        redis.delete(key(serverId, key));
    }

    @Override
    public Set<String> keys() {
        Set<String> result = new HashSet<>();
        String prefix = key(serverId, "");
        for (String fullKey : scanKeys(key(serverId, "*"))) {
            result.add(fullKey.startsWith(prefix) ? fullKey.substring(prefix.length()) : fullKey);
        }
        return result;
    }

    @Override
    public void clear() {
        Set<String> keys = scanKeys(key(serverId, "*"));
        if (!CollectionUtils.isEmpty(keys)) {
            redis.delete(keys);
        }
    }

    private Set<String> scanKeys(String pattern) {
        Set<String> result = new HashSet<>();
        try (Cursor<String> cursor = redis.scan(ScanOptions.scanOptions().match(pattern).count(SCAN_BATCH_SIZE).build())) {
            while (cursor.hasNext()) {
                result.add(cursor.next());
            }
        }
        return result;
    }
}
