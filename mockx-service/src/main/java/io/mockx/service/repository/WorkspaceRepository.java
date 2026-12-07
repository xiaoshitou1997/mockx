package io.mockx.service.repository;

import io.mockx.service.entity.WorkspaceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;


public interface WorkspaceRepository extends JpaRepository<WorkspaceEntity, Long> {

    int MAX_WORKSPACE_ROWS = 200;

    List<WorkspaceEntity> findByUserId(Long userId);

    List<WorkspaceEntity> findTop200ByUserId(Long userId);
}
