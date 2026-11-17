package io.mockx.service.cache;

import java.util.Set;

/**
 * 每个 Server 实例独立的临时缓存。脚本通过 {@code cache} 绑定访问。
 * <p>
 * 生命周期：Server 停止时 {@link #clear()}，Server 删除时由 {@link ServerCacheManager#evict} 移除。
 * 后端可替换为 Redis/Ehcache 实现，对脚本透明。
 */
public interface ServerCache {

    Object get(String key);

    void put(String key, Object value);

    void put(String key, Object value, int ttlSeconds);

    void remove(String key);

    Set<String> keys();

    void clear();
}
