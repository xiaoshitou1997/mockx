package io.mockx.service.cache;

import org.springframework.util.CollectionUtils;
import io.mockx.dto.cache.CacheSnapshotItem;
import io.mockx.util.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 实现的 per-server KV 缓存。key 形如 mockx:cache:{serverId}:{userKey}。
 * 脚本通过 cache.put(k,v,ttl) 访问，和原来的内存版语义一致，TTL 由 Redis EX 原生支持。
 */
@Component
public class ServerCacheManager {

    private static final Logger log = LoggerFactory.getLogger(ServerCacheManager.class);

    private final StringRedisTemplate redis;

    public ServerCacheManager(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * 脚本绑定用：获取该 server 的 cache 操作对象。
     */
    public ServerCache getOrCreate(long serverId) {
        return new RedisServerCache(redis, serverId);
    }

    public void clear(long serverId) {
        Set<String> keys = redis.keys(RedisServerCache.key(serverId, "*"));
        if (!CollectionUtils.isEmpty(keys)) redis.delete(keys);
    }

    public void evict(long serverId) {
        clear(serverId);
    }

    /**
     * 管理面板用：返回 key/value/剩余 TTL 秒的快照。
     */
    public List<CacheSnapshotItem> snapshot(long serverId) {
        Set<String> keys = redis.keys(RedisServerCache.key(serverId, "*"));
        List<CacheSnapshotItem> result = new ArrayList<>();
        if (keys == null) return result;
        String prefix = RedisServerCache.key(serverId, "");
        for (String fullKey : keys) {
            String userKey = fullKey.startsWith(prefix) ? fullKey.substring(prefix.length()) : fullKey;
            String json = redis.opsForValue().get(fullKey);
            if (json == null) continue;
            Long ttl = redis.getExpire(fullKey, TimeUnit.SECONDS);
            result.add(new CacheSnapshotItem(userKey, JsonUtils.readMap(json),
                    ttl == null || ttl < 0 ? 0 : ttl));
        }
        return result;
    }
}
