package io.mockx.service.repository;

import io.mockx.service.entity.WorkspaceMemberEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;


public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMemberEntity, Long> {

    int MAX_WORKSPACE_MEMBER_ROWS = 200;

    List<WorkspaceMemberEntity> findByUserId(Long userId);

    List<WorkspaceMemberEntity> findTop200ByUserId(Long userId);

    List<WorkspaceMemberEntity> findByWorkspaceId(Long workspaceId);

    List<WorkspaceMemberEntity> findTop200ByWorkspaceId(Long workspaceId);

    Optional<WorkspaceMemberEntity> findByWorkspaceIdAndUserId(Long workspaceId, Long userId);
}
