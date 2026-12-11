package io.mockx.service.repository;

import io.mockx.service.entity.ServerEntity;
import io.mockx.service.enums.ServerStatusEnum;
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

    int MAX_SERVER_ROWS = 1000;

    interface ServerNameView {
        Long getId();

        String getName();
    }

    @Query("select s.id as id, s.name as name from ServerEntity s")
    List<ServerNameView> findAllNames();

    @Query("select s.id as id, s.name as name from ServerEntity s")
    List<ServerNameView> findAllNames(Pageable pageable);

    @Query("select s.id as id, s.name as name from ServerEntity s where s.id in :ids")
    List<ServerNameView> findNamesByIds(@Param("ids") Collection<Long> ids);

    @Query("select s from ServerEntity s "
            + "where (:workspaceId is null or s.workspaceId = :workspaceId) "
            + "and (:status is null or s.status = :status)")
    List<ServerEntity> findByUserAndStatus(@Param("workspaceId") Long workspaceId, @Param("status") ServerStatusEnum status);

    @Query("select s from ServerEntity s "
            + "where (:workspaceId is null or s.workspaceId = :workspaceId) "
            + "and (:status is null or s.status = :status)")
    Page<ServerEntity> findByUserAndStatus(@Param("workspaceId") Long workspaceId,
                                           @Param("status") ServerStatusEnum status,
                                           Pageable pageable);

    @Query("select s from ServerEntity s "
            + "where s.userId = :userId "
            + "and (:status is null or s.status = :status)")
    List<ServerEntity> findByOwnerUserIdAndStatus(@Param("userId") Long userId, @Param("status") ServerStatusEnum status);

    @Query("select s from ServerEntity s "
            + "where s.userId = :userId "
            + "and (:status is null or s.status = :status)")
    Page<ServerEntity> findByOwnerUserIdAndStatus(@Param("userId") Long userId,
                                                   @Param("status") ServerStatusEnum status,
                                                   Pageable pageable);

    @Query("select count(s) from ServerEntity s "
            + "where s.workspaceId = :workspaceId and s.name = :name "
            + "and (:excludeId is null or s.id <> :excludeId)")
    long countByUserIdAndName(@Param("workspaceId") long workspaceId,
                              @Param("name") String name,
                              @Param("excludeId") Long excludeId);

    @Query("select count(s) from ServerEntity s "
            + "where s.port = :port and (:excludeId is null or s.id <> :excludeId)")
    long countByPort(@Param("port") Integer port, @Param("excludeId") Long excludeId);

    @Query("select s.port from ServerEntity s where s.port >= :from and s.port < :to")
    java.util.Set<Integer> findOccupiedPortsInRange(@Param("from") int from, @Param("to") int to);

    @Query(value = "select s.\"id\", s.\"name\", s.\"description\", s.\"environment\", s.\"tags\", s.\"protocol\", "
            + "s.\"host\", s.\"port\", s.\"tls_enabled\", s.\"cert_pem\", s.\"key_pem\", s.\"status\", "
            + "s.\"restart_required\", s.\"user_id\", s.\"workspace_id\", s.\"source_template_id\", s.\"panels_json\", "
            + "s.\"version\", "
            + "s.\"created_at\", s.\"updated_at\", s.\"created_by\", s.\"updated_by\" "
            + "from \"servers\" s "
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

    @Query(value = "select s.\"status\", count(*) from \"servers\" s "
            + "where (cast(:protocol as text) is null or s.\"protocol\" = cast(:protocol as text)) "
            + "and (cast(:environment as text) is null or s.\"environment\" = cast(:environment as text)) "
            + "and (cast(:tag as text) is null or lower(s.\"tags\") like lower(concat('%', cast(:tag as text), '%'))) "
            + "and (cast(:workspaceId as bigint) is null or s.\"workspace_id\" = cast(:workspaceId as bigint)) "
            + "and (cast(:keyword as text) is null or lower(s.\"name\") like lower(concat('%', cast(:keyword as text), '%')) "
            + "or lower(s.\"description\") like lower(concat('%', cast(:keyword as text), '%')) "
            + "or lower(s.\"host\") like lower(concat('%', cast(:keyword as text), '%'))) "
            + "group by s.\"status\"", nativeQuery = true)
    List<Object[]> statsByFilters(@Param("protocol") String protocol,
                                  @Param("environment") String environment,
                                  @Param("tag") String tag,
                                  @Param("workspaceId") Long workspaceId,
                                  @Param("keyword") String keyword);

    long countByStatus(ServerStatusEnum status);

    long countByWorkspaceId(Long workspaceId);

    long countByWorkspaceIdAndStatus(Long workspaceId, ServerStatusEnum status);

    long countByUserId(Long userId);

    long countByUserIdAndStatus(Long userId, ServerStatusEnum status);

    @Modifying
    @Transactional
    @Query("update ServerEntity s set s.status = :status where s.id = :id")
    int updateStatus(@Param("id") Long id, @Param("status") ServerStatusEnum status);

    @Modifying
    @Transactional
    @Query("update ServerEntity s set s.restartRequired = :required where s.id = :id")
    int updateRestartRequired(@Param("id") Long id, @Param("required") boolean required);
}
