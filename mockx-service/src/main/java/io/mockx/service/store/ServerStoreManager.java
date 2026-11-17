package io.mockx.service.store;

import io.mockx.util.JsonUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Redis Hash 实现的 per-server 文档存储。
 * <ul>
 *   <li>每个 collection 一个 Hash：key = mockx:store:{serverId}:{collection}</li>
 *   <li>Hash field = 文档 id，value = JSON</li>
 *   <li>find：HGETALL + 内存子集匹配（轻量业务态，数据量小够用）</li>
 * </ul>
 * 未来切 Mongo/ES 只需实现 ServerStore 接口。
 */
@Component
public class ServerStoreManager {

    private final StringRedisTemplate redis;

    public ServerStoreManager(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public ServerStore getOrCreate(long serverId) {
        return new RedisServerStore(redis, serverId);
    }

    public List<Map<String, Object>> snapshot(long serverId, String collection, int limit) {
        List<Map<String, Object>> all = findAll(serverId, collection);
        if (limit > 0 && all.size() > limit) return all.subList(0, limit);
        return all;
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
            for (String col : collections) redis.delete(RedisServerStore.hashKey(serverId, col));
        }
        redis.delete(RedisServerStore.indexKey(serverId));
    }

    private List<Map<String, Object>> findAll(long serverId, String collection) {
        Map<Object, Object> raw = redis.opsForHash().entries(RedisServerStore.hashKey(serverId, collection));
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object v : raw.values()) {
            result.add(JsonUtils.readMap(String.valueOf(v)));
        }
        return result;
    }
}
