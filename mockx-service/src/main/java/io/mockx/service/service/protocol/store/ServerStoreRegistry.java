package io.mockx.service.service.protocol.store;

import io.mockx.common.util.JsonUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.mockx.service.config.ServerRuntimeProperties;
import io.mockx.service.service.protocol.store.RedisServerStore;
import io.mockx.service.service.protocol.store.ServerStore;


@Component
public class ServerStoreRegistry {

    private static final long SCAN_BATCH_SIZE = 500;

    private final StringRedisTemplate redis;
    private final io.mockx.service.config.ServerRuntimeProperties properties;

    public ServerStoreRegistry(StringRedisTemplate redis, io.mockx.service.config.ServerRuntimeProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public ServerStore getOrCreate(long serverId) {
        return new RedisServerStore(redis, serverId, java.time.Duration.ofHours(properties.getStoreTtlHours()));
    }

    public List<Map<String, Object>> snapshot(long serverId, String collection, int limit) {
        List<Map<String, Object>> result = new ArrayList<>();
        org.springframework.data.redis.core.ScanOptions options = org.springframework.data.redis.core.ScanOptions.scanOptions()
                .count(SCAN_BATCH_SIZE).build();
        try (org.springframework.data.redis.core.Cursor<Map.Entry<Object, Object>> cursor =
                     redis.<Object, Object>opsForHash().scan(RedisServerStore.hashKey(serverId, collection), options)) {
            while (cursor.hasNext()) {
                result.add(JsonUtils.readMap(String.valueOf(cursor.next().getValue())));
                if (limit > 0 && result.size() >= limit) {
                    break;
                }
            }
        }
        return result;
    }

    public Map<String, List<Map<String, Object>>> snapshotAll(long serverId, int limitPerCollection) {
        Map<String, List<Map<String, Object>>> result = new LinkedHashMap<>();
        for (String col : listCollections(serverId)) {
            result.put(col, snapshot(serverId, col, limitPerCollection));
        }
        return result;
    }

    public List<String> listCollections(long serverId) {
        Set<String> members = redis.opsForSet().members(RedisServerStore.indexKey(serverId));
        return members == null ? Collections.emptyList() : new ArrayList<>(members);
    }

    public void clear(long serverId) {
        Set<String> collections = redis.opsForSet().members(RedisServerStore.indexKey(serverId));
        if (collections != null) {
            for (String col : collections) {
                redis.delete(RedisServerStore.hashKey(serverId, col));
            }
        }
        redis.delete(RedisServerStore.indexKey(serverId));
    }

}
