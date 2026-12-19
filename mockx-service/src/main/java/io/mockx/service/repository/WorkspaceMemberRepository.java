package io.mockx.service.repository;

import io.mockx.service.entity.WorkspaceMemberEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;


public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMemberEntity, Long> {

    int MAX_WORKSPACE_MEMBER_ROWS = 200;

    List<WorkspaceMemberEntity> findByUserId(Long userId);

    List<WorkspaceMemberEntity> findTop200ByUserId(Long userId);

    List<WorkspaceMemberEntity> findByWorkspaceId(Long workspaceId);

    List<WorkspaceMemberEntity> findTop200ByWorkspaceId(Long workspaceId);

    Optional<WorkspaceMemberEntity> findByWorkspaceIdAndUserId(Long workspaceId, Long userId);

    /** 管理台工作区监管条目计数（2026-12-19 深度缺口批）：按工作区分组成员数。 */
    @Query("select m.workspaceId, count(m) from WorkspaceMemberEntity m where m.workspaceId in :ids group by m.workspaceId")
    List<Object[]> countByWorkspaceIds(@Param("ids") Collection<Long> ids);
}
