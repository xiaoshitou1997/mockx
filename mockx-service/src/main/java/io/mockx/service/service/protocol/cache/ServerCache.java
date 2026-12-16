package io.mockx.service.service.protocol.cache;

import java.util.Set;


public interface ServerCache {

    Object get(String key);

    void put(String key, Object value);

    void put(String key, Object value, int ttlSeconds);

    void remove(String key);

    Set<String> keys();

    void clear();
}
