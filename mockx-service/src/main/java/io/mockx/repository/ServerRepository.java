package io.mockx.repository;

import io.mockx.entity.ServerEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.ServerEnvironment;
import io.mockx.enums.ServerStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

public interface ServerRepository extends JpaRepository<ServerEntity, Long> {

    /** 仪表盘名称映射投影：只取 id/name，不拉全字段实体（全表规模随业务增长）。 */
    interface ServerNameView {
        Long getId();

        String getName();
    }

    @Query("select s.id as id, s.name as name from ServerEntity s")
    List<ServerNameView> findAllNames();

    /** 批量取名称投影：供列表页一次性映射，避免逐行单查（规范条款 22）。 */
    @Query("select s.id as id, s.name as name from ServerEntity s where s.id in :ids")
    List<ServerNameView> findNamesByIds(@Param("ids") Collection<Long> ids);

    @Query("select s from ServerEntity s "
            + "where (:workspaceId is null or s.workspaceId = :workspaceId) "
            + "and (:status is null or s.status = :status)")
    List<ServerEntity> findByUserAndStatus(@Param("workspaceId") Long workspaceId, @Param("status") ServerStatus status);

    @Query("select s from ServerEntity s "
            + "where s.userId = :userId "
            + "and (:status is null or s.status = :status)")
    List<ServerEntity> findByOwnerUserIdAndStatus(@Param("userId") Long userId, @Param("status") ServerStatus status);

    @Query("select count(s) from ServerEntity s "
            + "where s.workspaceId = :workspaceId and s.name = :name "
            + "and (:excludeId is null or s.id <> :excludeId)")
    long countByUserIdAndName(@Param("workspaceId") long workspaceId,
                              @Param("name") String name,
                              @Param("excludeId") Long excludeId);

    @Query("select count(s) from ServerEntity s "
            + "where s.port = :port and (:excludeId is null or s.id <> :excludeId)")
    long countByPort(@Param("port") Integer port, @Param("excludeId") Long excludeId);

    // native + 每参数显式 cast + 标识符显式小写引号：converter 属性（tags）在 Hibernate 7 JPQL 下被推断为
    // bytea 绑定（lower(bytea) 不存在）；PG 对 (null 参数 is null) 无法推断占位符类型；H2 测试库（DATABASE_TO_LOWER）
    // 表存小写而未加引号标识符折叠大写会 miss——引号小写在 PG/H2 双方言都精确命中。排序交由 Pageable 注入
    // （Sort 属性用带引号列名，见 ServerService.page）
    @Query(value = "select s.* from \"servers\" s "
            + "where (cast(:protocol as text) is null or s.\"protocol\" = cast(:protocol as text)) "
            + "and (cast(:status as text) is null or s.\"status\" = cast(:status as text)) "
            + "and (cast(:environment as text) is null or s.\"environment\" = cast(:environment as text)) "
            + "and (cast(:tag as text) is null or lower(s.\"tags\") like lower(concat('%', cast(:tag as text), '%'))) "
            + "and (cast(:workspaceId as bigint) is null or s.\"workspace_id\" = cast(:workspaceId as bigint)) "
            + "and (cast(:keyword as text) is null or lower(s.\"name\") like lower(concat('%', cast(:keyword as text), '%')) "
            + "or lower(s.\"description\") like lower(concat('%', cast(:keyword as text), '%')) "
            + "or lower(s.\"host\") like lower(concat('%', cast(:keyword as text), '%')))",
            nativeQuery = true)
    Page<ServerEntity> findPage(@Param("protocol") String protocol,
                                @Param("status") String status,
                                @Param("environment") String environment,
                                @Param("tag") String tag,
                                @Param("workspaceId") Long workspaceId,
                                @Param("keyword") String keyword,
                                Pageable pageable);

    long countByStatus(ServerStatus status);

    long countByWorkspaceId(Long workspaceId);

    long countByWorkspaceIdAndStatus(Long workspaceId, ServerStatus status);

    long countByUserId(Long userId);

    long countByUserIdAndStatus(Long userId, ServerStatus status);

    @Modifying
    @Transactional
    @Query("update ServerEntity s set s.status = :status where s.id = :id")
    int updateStatus(@Param("id") Long id, @Param("status") ServerStatus status);

    @Modifying
    @Transactional
    @Query("update ServerEntity s set s.restartRequired = :required where s.id = :id")
    int updateRestartRequired(@Param("id") Long id, @Param("required") boolean required);
}
