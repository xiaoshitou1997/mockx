package io.mockx.service.store;

import java.util.List;
import java.util.Map;

/**
 * 每个 Server 实例的业务文档存储。脚本通过 {@code store} 绑定访问。
 * <p>
 * 模型：collection（类似表）+ document（JSON 对象）。
 * query 用 {@link io.mockx.util.MatchUtils#matches} 子集匹配语义（和 Scene condition 一致）。
 * <p>
 * 默认实现 Redis（Hash），未来可换 Mongo / JPA 实现，对脚本透明。
 */
public interface ServerStore {

    /**
     * 插入文档，返回生成的 id。
     */
    String insert(String collection, Map<String, Object> doc);

    /**
     * 按 id 取单条。
     */
    Map<String, Object> findById(String collection, String id);

    /**
     * 按 query 子集匹配取多条。limit &le; 0 表示全部。
     */
    List<Map<String, Object>> find(String collection, Map<String, Object> query, int limit);

    /**
     * 按 query 子集匹配取第一条，没有返回 null。
     */
    Map<String, Object> findOne(String collection, Map<String, Object> query);

    /**
     * 按 query 子集匹配计数。
     */
    long count(String collection, Map<String, Object> query);

    /**
     * 按 id 更新（合并 patch 字段），返回是否成功。
     */
    boolean update(String collection, String id, Map<String, Object> patch);

    /**
     * 按 id 删除，返回是否成功。
     */
    boolean remove(String collection, String id);

    /**
     * 按 query 子集匹配删除，返回删除条数。
     */
    long removeByQuery(String collection, Map<String, Object> query);

    /**
     * 列出当前 server 的所有 collection 名。
     */
    List<String> collections();
}
