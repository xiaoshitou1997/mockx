package io.mockx.service.service.protocol.store;

import java.util.List;
import java.util.Map;


public interface ServerStore {

    String insert(String collection, Map<String, Object> doc);

    Map<String, Object> findById(String collection, String id);

    List<Map<String, Object>> find(String collection, Map<String, Object> query, int limit);

    Map<String, Object> findOne(String collection, Map<String, Object> query);

    long count(String collection, Map<String, Object> query);

    boolean update(String collection, String id, Map<String, Object> patch);

    boolean remove(String collection, String id);

    long removeByQuery(String collection, Map<String, Object> query);

    List<String> collections();
}
