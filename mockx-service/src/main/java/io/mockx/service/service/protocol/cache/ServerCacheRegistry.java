package io.mockx.service.service.protocol.cache;

import io.mockx.service.response.cache.CacheSnapshotEntry;
import io.mockx.common.util.JsonUtils;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import io.mockx.service.service.protocol.cache.RedisServerCache;
import io.mockx.service.service.protocol.cache.ServerCache;

import io.mockx.service.config.ServerRuntimeProperties;

@Component
public class ServerCacheRegistry {

    private static final long SCAN_BATCH_SIZE = 500;

    private final StringRedisTemplate redis;
    private final io.mockx.service.config.ServerRuntimeProperties properties;

    public ServerCacheRegistry(StringRedisTemplate redis, io.mockx.service.config.ServerRuntimeProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public ServerCache getOrCreate(long serverId) {
        return new RedisServerCache(redis, serverId, properties.getCacheTtlSeconds());
    }

    public void clear(long serverId) {
        Set<String> keys = scanKeys(RedisServerCache.key(serverId, "*"));
        if (!CollectionUtils.isEmpty(keys)) {
            redis.delete(keys);
        }
    }

    public void evict(long serverId) {
        clear(serverId);
    }

    public List<CacheSnapshotEntry> snapshot(long serverId) {
        Set<String> keys = scanKeys(RedisServerCache.key(serverId, "*"));
        List<CacheSnapshotEntry> result = new ArrayList<>();
        String prefix = RedisServerCache.key(serverId, "");
        for (String fullKey : keys) {
            String userKey = fullKey.startsWith(prefix) ? fullKey.substring(prefix.length()) : fullKey;
            String json = redis.opsForValue().get(fullKey);
            if (json == null) {
                continue;
            }
            Long ttl = redis.getExpire(fullKey, TimeUnit.SECONDS);
            result.add(new CacheSnapshotEntry(userKey, JsonUtils.readMap(json),
                    ttl == null || ttl < 0 ? 0 : ttl));
        }
        return result;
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
