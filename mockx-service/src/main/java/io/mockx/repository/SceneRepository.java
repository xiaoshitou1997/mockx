package io.mockx.repository;

import io.mockx.entity.SceneEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SceneRepository extends JpaRepository<SceneEntity, Long> {

    List<SceneEntity> findByEndpointIdOrderByIdAsc(Long endpointId);

    /** 批量按 endpoint 取场景（消除逐 endpoint 循环单查），按 id 升序保证组内顺序稳定。 */
    List<SceneEntity> findByEndpointIdInOrderByIdAsc(java.util.Collection<Long> endpointIds);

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
