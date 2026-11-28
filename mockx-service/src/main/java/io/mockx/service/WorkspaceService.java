package io.mockx.service;

import io.mockx.dto.workspace.WorkspaceView;
import io.mockx.dto.workspace.WorkspaceMemberView;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.entity.UserEntity;
import io.mockx.entity.WorkspaceEntity;
import io.mockx.entity.WorkspaceMemberEntity;
import io.mockx.enums.WorkspaceMemberRole;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.repository.WorkspaceMemberRepository;
import io.mockx.repository.WorkspaceRepository;
import io.mockx.repository.UserRepository;
import io.mockx.security.SecurityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class WorkspaceService {
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final ServerRepository serverRepository;
    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final ServerManager serverManager;
    private final AiDataCleanupService aiDataCleanupService;

    @Autowired
    public WorkspaceService(WorkspaceRepository workspaceRepository,
                            WorkspaceMemberRepository memberRepository,
                            UserRepository userRepository,
                            ServerRepository serverRepository,
                            EndpointRepository endpointRepository,
                            SceneRepository sceneRepository,
                            @Lazy ServerManager serverManager,
                            AiDataCleanupService aiDataCleanupService) {
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.serverRepository = serverRepository;
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.serverManager = serverManager;
        this.aiDataCleanupService = aiDataCleanupService;
    }

    @Transactional
    public WorkspaceView create(String name) {
        // 2026-09-20 裁决：admin 为纯管理角色，不创建业务工作区（业务操作请使用普通用户账号）
        if (SecurityUtils.isAdmin())
            throw new ServiceException(MockxErrorCodeEnum.ADMIN_CANNOT_CREATE_WORKSPACE);
        if (name == null || name.trim().isEmpty())
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_NAME_EMPTY);
        WorkspaceEntity workspace = new WorkspaceEntity();
        workspace.setName(name.trim());
        workspace.setUserId(SecurityUtils.currentUserId());
        workspaceRepository.save(workspace);
        return new WorkspaceView(workspace.getId(), workspace.getName(), "OWNER");
    }

    public List<WorkspaceView> mine() {
        List<WorkspaceView> views = new ArrayList<>();
        for (WorkspaceEntity workspace : workspaceRepository.findByUserId(SecurityUtils.currentUserId())) {
            views.add(new WorkspaceView(workspace.getId(), workspace.getName(), "OWNER"));
        }
        memberRepository.findByUserId(SecurityUtils.currentUserId()).stream().map(member -> {
            WorkspaceEntity workspace = workspaceRepository.findById(member.getWorkspaceId()).orElse(null);
            if (workspace == null) return null;
            return new WorkspaceView(workspace.getId(), workspace.getName(), member.getRole().name());
        }).filter(Objects::nonNull).forEach(views::add);
        return views;
    }

    /** 读：admin 跨工作区只读放行（SERVER_VIEW_ALL 语义）。 */
    public void requireRead(Long workspaceId) {
        requireRole(workspaceId, WorkspaceMemberRole.VIEWER, true);
    }

    /** 写：admin 一律拒绝（2026-09-20 裁决：纯管理角色，即使被加为工作区成员也不可写业务配置）。 */
    public void requireWrite(Long workspaceId) {
        if (SecurityUtils.isAdmin())
            throw new ServiceException(MockxErrorCodeEnum.ADMIN_ONLY_VIEW);
        requireRole(workspaceId, WorkspaceMemberRole.EDITOR, false);
    }

    public void requireOwner(Long workspaceId) {
        if (!workspaceRepository.findById(workspaceId)
                .map(workspace -> SecurityUtils.currentUserId().equals(workspace.getUserId())).orElse(false))
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_FORBIDDEN);
    }

    @Transactional
    public void addMember(Long workspaceId, String username, String role) {
        requireOwner(workspaceId);
        WorkspaceMemberRole workspaceRole;
        try {
            workspaceRole = WorkspaceMemberRole.valueOf(role);
        } catch (Exception e) {
            throw new ServiceException(MockxErrorCodeEnum.INVALID_WORKSPACE_ROLE);
        }
        UserEntity user = userRepository.findByUsername(username);
        if (user == null) throw new ServiceException(MockxErrorCodeEnum.USER_NOT_FOUND);
        WorkspaceMemberEntity member = memberRepository.findByWorkspaceIdAndUserId(workspaceId, user.getId())
                .orElseGet(WorkspaceMemberEntity::new);
        member.setWorkspaceId(workspaceId);
        member.setUserId(user.getId());
        member.setRole(workspaceRole);
        memberRepository.save(member);
    }

    @Transactional
    public WorkspaceView rename(Long workspaceId, String name) {
        requireOwner(workspaceId);
        if (name == null || name.trim().isEmpty())
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_NAME_EMPTY);
        WorkspaceEntity workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.WORKSPACE_NOT_FOUND));
        workspace.setName(name.trim());
        workspaceRepository.save(workspace);
        return new WorkspaceView(workspace.getId(), workspace.getName(), "OWNER");
    }

    public List<WorkspaceMemberView> listMembers(Long workspaceId) {
        requireOwner(workspaceId);
        WorkspaceEntity workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.WORKSPACE_NOT_FOUND));
        List<WorkspaceMemberEntity> members = memberRepository.findByWorkspaceId(workspaceId);
        // Batch-load member users and the owner in one query (rule 22: no N+1).
        Set<Long> userIds = new LinkedHashSet<>();
        userIds.add(workspace.getUserId());
        members.forEach(member -> userIds.add(member.getUserId()));
        Map<Long, UserEntity> usersById = new HashMap<>();
        for (UserEntity u : userRepository.findAllById(userIds)) {
            usersById.put(u.getId(), u);
        }
        List<WorkspaceMemberView> views = new ArrayList<>();
        UserEntity owner = usersById.get(workspace.getUserId());
        if (owner == null) {
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_NOT_FOUND);
        }
        views.add(memberView(owner.getId(), owner.getUsername(), owner.getName(), "OWNER"));
        for (WorkspaceMemberEntity m : members) {
            UserEntity u = usersById.get(m.getUserId());
            if (u == null) continue;
            views.add(memberView(u.getId(), u.getUsername(), u.getName(), m.getRole().name()));
        }
        return views;
    }

    @Transactional
    public void removeMember(Long workspaceId, Long userId) {
        WorkspaceEntity workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.WORKSPACE_NOT_FOUND));
        Long currentUserId = SecurityUtils.currentUserId();
        boolean isOwner = currentUserId.equals(workspace.getUserId());
        boolean isSelf = currentUserId.equals(userId);
        if (!isOwner && !isSelf)
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_FORBIDDEN);
        if (isOwner && isSelf)
            throw new ServiceException(MockxErrorCodeEnum.CANNOT_REMOVE_OWNER);
        memberRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .ifPresent(memberRepository::delete);
    }

    /** Owner 修改成员角色（F03）：仅 EDITOR/VIEWER 互转，OWNER 角色随创建者不可改。 */
    @Transactional
    public void updateMemberRole(Long workspaceId, Long userId, String role) {
        requireOwner(workspaceId);
        WorkspaceEntity workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.WORKSPACE_NOT_FOUND));
        if (userId.equals(workspace.getUserId()))
            throw new ServiceException(MockxErrorCodeEnum.CANNOT_REMOVE_OWNER);
        WorkspaceMemberRole workspaceRole;
        try {
            workspaceRole = WorkspaceMemberRole.valueOf(role);
        } catch (Exception e) {
            // 枚举仅 EDITOR/VIEWER，"OWNER" 会在此被拒绝（Owner 由创建者隐含）
            throw new ServiceException(MockxErrorCodeEnum.INVALID_WORKSPACE_ROLE);
        }
        WorkspaceMemberEntity member = memberRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.WORKSPACE_MEMBER_NOT_FOUND));
        member.setRole(workspaceRole);
        memberRepository.save(member);
    }

    @Transactional
    public void transferOwnership(Long workspaceId, String username) {
        requireOwner(workspaceId);
        WorkspaceEntity workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.WORKSPACE_NOT_FOUND));
        UserEntity target = userRepository.findByUsername(username);
        if (target == null) throw new ServiceException(MockxErrorCodeEnum.USER_NOT_FOUND);
        Long currentUserId = SecurityUtils.currentUserId();
        if (target.getId().equals(currentUserId))
            throw new ServiceException(MockxErrorCodeEnum.CANNOT_TRANSFER_TO_SELF);
        WorkspaceMemberEntity oldOwnerMember = memberRepository.findByWorkspaceIdAndUserId(workspaceId, currentUserId)
                .orElseGet(WorkspaceMemberEntity::new);
        oldOwnerMember.setWorkspaceId(workspaceId);
        oldOwnerMember.setUserId(currentUserId);
        oldOwnerMember.setRole(WorkspaceMemberRole.EDITOR);
        memberRepository.save(oldOwnerMember);
        memberRepository.findByWorkspaceIdAndUserId(workspaceId, target.getId())
                .ifPresent(memberRepository::delete);
        workspace.setUserId(target.getId());
        workspaceRepository.save(workspace);
    }

    @Transactional
    public void delete(Long workspaceId) {
        requireOwner(workspaceId);
        WorkspaceEntity workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.WORKSPACE_NOT_FOUND));
        serverManager.stopAllInWorkspace(workspaceId);
        List<ServerEntity> servers = serverRepository.findByUserAndStatus(workspaceId, null);
        for (ServerEntity server : servers) {
            List<EndpointEntity> endpoints = endpointRepository.findByServerIdOrderByIdDesc(server.getId());
            for (EndpointEntity endpoint : endpoints) {
                sceneRepository.deleteByEndpointId(endpoint.getId());
            }
            endpointRepository.deleteByServerId(server.getId());
            aiDataCleanupService.deleteByServerId(server.getId());
            serverRepository.deleteById(server.getId());
            serverManager.destroyCache(server.getId());
        }
        for (WorkspaceMemberEntity m : memberRepository.findByWorkspaceId(workspaceId)) {
            memberRepository.delete(m);
        }
        workspaceRepository.delete(workspace);
    }

    private WorkspaceMemberView memberView(Long userId, String username, String name, String role) {
        return new WorkspaceMemberView(userId, username, name, role);
    }

    private void requireRole(Long workspaceId, WorkspaceMemberRole required, boolean adminReadBypass) {
        if (adminReadBypass && SecurityUtils.isAdmin()) return;
        if (workspaceRepository.findById(workspaceId).map(workspace -> SecurityUtils.currentUserId().equals(workspace.getUserId())).orElse(false))
            return;
        WorkspaceMemberEntity member = memberRepository.findByWorkspaceIdAndUserId(workspaceId, SecurityUtils.currentUserId())
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.WORKSPACE_FORBIDDEN));
        if (member.getRole().ordinal() > required.ordinal())
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_FORBIDDEN);
    }
}
