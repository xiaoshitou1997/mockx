package io.mockx.service.service.protocol.store;

import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Set;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.mockx.service.service.protocol.store.ServerStore;

public class RedisServerStore implements ServerStore {

    private static final String PREFIX = "mockx:store:";

    private final StringRedisTemplate redis;
    private final long serverId;
    private final Duration ttl;

    RedisServerStore(StringRedisTemplate redis, long serverId, Duration ttl) {
        this.redis = redis;
        this.serverId = serverId;
        this.ttl = ttl;
    }

    static String hashKey(long serverId, String collection) {
        return PREFIX + serverId + ":" + collection;
    }

    static String indexKey(long serverId) {
        return PREFIX + serverId + ":__collections__";
    }

    @Override
    public String insert(String collection, Map<String, Object> doc) {
        String id = String.valueOf(doc.getOrDefault("id", UUID.randomUUID().toString().substring(0, 8)));
        doc.put("id", id);
        redis.opsForHash().put(hashKey(serverId, collection), id, JsonUtils.write(doc));
        redis.opsForSet().add(indexKey(serverId), collection);
        touchTtl(collection);
        return id;
    }

    private void touchTtl(String collection) {
        redis.expire(hashKey(serverId, collection), ttl);
        redis.expire(indexKey(serverId), ttl);
    }

    @Override
    public Map<String, Object> findById(String collection, String id) {
        Object v = redis.opsForHash().get(hashKey(serverId, collection), id);
        if (v == null) {
            return null;
        }
        return JsonUtils.readMap(String.valueOf(v));
    }

    @Override
    public List<Map<String, Object>> find(String collection, Map<String, Object> query, int limit) {
        List<Map<String, Object>> all = findAll(collection);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> doc : all) {
            if (query == null || query.isEmpty() || MatchUtils.matches(query, doc)) {
                result.add(doc);
                if (limit > 0 && result.size() >= limit) {
                    break;
                }
            }
        }
        return result;
    }

    @Override
    public Map<String, Object> findOne(String collection, Map<String, Object> query) {
        List<Map<String, Object>> r = find(collection, query, 1);
        return r.isEmpty() ? null : r.get(0);
    }

    @Override
    public long count(String collection, Map<String, Object> query) {
        return find(collection, query, 0).size();
    }

    @Override
    public boolean update(String collection, String id, Map<String, Object> patch) {
        Map<String, Object> doc = findById(collection, id);
        if (doc == null) {
            return false;
        }
        doc.putAll(patch);
        doc.put("id", id);
        redis.opsForHash().put(hashKey(serverId, collection), id, JsonUtils.write(doc));
        touchTtl(collection);
        return true;
    }

    @Override
    public boolean remove(String collection, String id) {
        boolean removed = redis.opsForHash().delete(hashKey(serverId, collection), id) > 0;
        touchTtl(collection);
        return removed;
    }

    @Override
    public long removeByQuery(String collection, Map<String, Object> query) {
        List<Map<String, Object>> matched = find(collection, query, 0);
        long n = 0;
        for (Map<String, Object> doc : matched) {
            Object id = doc.get("id");
            if (id != null && redis.opsForHash().delete(hashKey(serverId, collection), String.valueOf(id)) > 0) {
                n++;
            }
        }
        touchTtl(collection);
        return n;
    }

    @Override
    public List<String> collections() {
        Set<String> members = redis.opsForSet().members(indexKey(serverId));
        return members == null ? Collections.emptyList() : new ArrayList<>(members);
    }

    private List<Map<String, Object>> findAll(String collection) {
        Map<Object, Object> raw = redis.opsForHash().entries(hashKey(serverId, collection));
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object v : raw.values()) {
            result.add(JsonUtils.readMap(String.valueOf(v)));
        }
        return result;
    }
}
