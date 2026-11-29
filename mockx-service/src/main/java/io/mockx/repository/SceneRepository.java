package io.mockx.repository;

import io.mockx.entity.SceneEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

import java.util.Collection;
public interface SceneRepository extends JpaRepository<SceneEntity, Long> {

    List<SceneEntity> findByEndpointIdOrderByIdAsc(Long endpointId);

    /** Batch-fetch scenes by endpoint (eliminates per-endpoint single queries), ordered by id asc to keep ordering within each group stable. */
    List<SceneEntity> findByEndpointIdInOrderByIdAsc(Collection<Long> endpointIds);

    Page<SceneEntity> findByEndpointId(Long endpointId, Pageable pageable);

    void deleteByEndpointId(Long endpointId);

    long countByEndpointId(Long endpointId);

    @Query("select count(s) from SceneEntity s where s.endpointId in "
            + "(select e.id from EndpointEntity e where e.serverId = :serverId)")
    long countByServerId(@Param("serverId") Long serverId);

    @Query("select count(s) from SceneEntity s where s.endpointId in "
            + "(select e.id from EndpointEntity e where e.serverId in "
            + "(select v.id from ServerEntity v where v.workspaceId = :workspaceId))")
    long countByWorkspaceId(@Param("workspaceId") Long workspaceId);

    @Query("select count(s) from SceneEntity s where s.endpointId in "
            + "(select e.id from EndpointEntity e where e.serverId in "
            + "(select v.id from ServerEntity v where v.userId = :userId))")
    long countByUserId(@Param("userId") Long userId);
}
