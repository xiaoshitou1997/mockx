package io.mockx.repository;

import io.mockx.entity.WorkspaceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkspaceRepository extends JpaRepository<WorkspaceEntity, Long> {
    List<WorkspaceEntity> findByUserId(Long userId);
}
