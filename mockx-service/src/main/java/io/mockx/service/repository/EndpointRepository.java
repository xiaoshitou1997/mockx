package io.mockx.service.repository;

import io.mockx.service.entity.EndpointEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import io.mockx.service.entity.ServerEntity;


public interface EndpointRepository extends JpaRepository<EndpointEntity, Long> {

    int MAX_ENDPOINT_ROWS = 200;

    List<EndpointEntity> findByServerIdOrderByIdDesc(Long serverId);

    List<EndpointEntity> findTop200ByServerIdOrderByIdDesc(Long serverId);

    Page<EndpointEntity> findByServerId(Long serverId, Pageable pageable);

    void deleteByServerId(Long serverId);

    long countByServerId(Long serverId);

    @Query("select count(e) from EndpointEntity e where e.serverId in "
            + "(select s.id from ServerEntity s where s.workspaceId = :workspaceId)")
    long countByWorkspaceId(@Param("workspaceId") Long workspaceId);

    @Query("select count(e) from EndpointEntity e where e.serverId in "
            + "(select s.id from ServerEntity s where s.userId = :userId)")
    long countByUserId(@Param("userId") Long userId);
}
