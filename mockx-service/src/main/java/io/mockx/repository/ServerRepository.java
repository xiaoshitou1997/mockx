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

import java.util.List;

public interface ServerRepository extends JpaRepository<ServerEntity, Long> {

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

    @Query("select s from ServerEntity s "
            + "where (:protocol is null or s.protocol = :protocol) "
            + "and (:status is null or s.status = :status) "
            + "and (:environment is null or s.environment = :environment) "
            + "and (:tag is null or lower(s.tags) like lower(concat('%', :tag, '%'))) "
            + "and (:workspaceId is null or s.workspaceId = :workspaceId) "
            + "and (:keyword is null or lower(s.name) like lower(concat('%', :keyword, '%')) "
            + "or lower(s.description) like lower(concat('%', :keyword, '%')) "
            + "or lower(s.host) like lower(concat('%', :keyword, '%')))")
    Page<ServerEntity> findPage(@Param("protocol") Protocol protocol,
                                @Param("status") ServerStatus status,
                                @Param("environment") ServerEnvironment environment,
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
