package io.mockx.service.repository;

import io.mockx.service.entity.SceneEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.ServerEntity;


public interface SceneRepository extends JpaRepository<SceneEntity, Long> {

    int MAX_SCENE_ROWS = 200;

    List<SceneEntity> findByEndpointIdOrderByIdAsc(Long endpointId);

    List<SceneEntity> findTop200ByEndpointIdOrderByIdAsc(Long endpointId);

    List<SceneEntity> findByEndpointIdInOrderByIdAsc(Collection<Long> endpointIds);

    Page<SceneEntity> findByEndpointId(Long endpointId, Pageable pageable);

    void deleteByEndpointIdIn(Collection<Long> endpointIds);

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
