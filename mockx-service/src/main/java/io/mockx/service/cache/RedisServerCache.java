package io.mockx.service.cache;

import org.springframework.util.CollectionUtils;
import io.mockx.util.JsonUtils;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public class RedisServerCache implements ServerCache {

    private static final String PREFIX = "mockx:cache:";
    private static final int DEFAULT_TTL_SECONDS = 3600;

    private final StringRedisTemplate redis;
    private final long serverId;

    RedisServerCache(StringRedisTemplate redis, long serverId) {
        this.redis = redis;
        this.serverId = serverId;
    }

    static String key(long serverId, String key) {
        return PREFIX + serverId + ":" + key;
    }

    @Override
    public Object get(String key) {
        String json = redis.opsForValue().get(key(serverId, key));
        if (json == null) return null;
        return JsonUtils.readMap(json);
    }

    @Override
    public void put(String key, Object value) {
        put(key, value, DEFAULT_TTL_SECONDS);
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
        Set<String> keys = redis.keys(key(serverId, "*"));
        Set<String> result = new HashSet<>();
        if (keys == null) return result;
        String prefix = key(serverId, "");
        for (String fullKey : keys) {
            result.add(fullKey.startsWith(prefix) ? fullKey.substring(prefix.length()) : fullKey);
        }
        return result;
    }

    @Override
    public void clear() {
        Set<String> keys = redis.keys(key(serverId, "*"));
        if (!CollectionUtils.isEmpty(keys)) redis.delete(keys);
    }
}
