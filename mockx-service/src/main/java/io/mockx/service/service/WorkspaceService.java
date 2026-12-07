package io.mockx.service.service;

import io.mockx.service.response.workspace.RenameWorkspaceResponse;
import io.mockx.service.response.workspace.ListWorkspaceResponse;
import io.mockx.service.response.workspace.ListWorkspaceMemberResponse;
import io.mockx.service.response.workspace.CreateWorkspaceResponse;
import io.mockx.service.response.workspace.ListWorkspaceResponseItem;
import io.mockx.service.response.workspace.ListWorkspaceMemberResponseItem;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.WorkspaceMemberEntity;
import io.mockx.service.enums.WorkspaceMemberRoleEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.WorkspaceMemberRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.security.SecurityUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Objects;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;
import io.mockx.service.service.AiDataCleanupService;
import io.mockx.service.service.ServerManager;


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
    public CreateWorkspaceResponse create(String name) {
        Asserts.isTrue(!SecurityUtils.isAdmin(), AdminErrorCodeEnum.ADMIN_CANNOT_CREATE_WORKSPACE);
        WorkspaceEntity workspace = new WorkspaceEntity();
        workspace.setName(StringUtils.trim(name));
        workspace.setUserId(SecurityUtils.currentUserId());
        workspaceRepository.save(workspace);
        return new CreateWorkspaceResponse(new ListWorkspaceResponseItem(workspace.getId(), workspace.getName(), "OWNER"));
    }

    @Transactional(readOnly = true)
    public ListWorkspaceResponse listMine() {
        List<ListWorkspaceResponseItem> views = new ArrayList<>();
        for (WorkspaceEntity workspace : workspaceRepository.findTop200ByUserId(SecurityUtils.currentUserId())) {
            views.add(new ListWorkspaceResponseItem(workspace.getId(), workspace.getName(), "OWNER"));
        }
        List<WorkspaceMemberEntity> memberships = memberRepository.findTop200ByUserId(SecurityUtils.currentUserId());
        if (memberships.isEmpty()) {
            return new ListWorkspaceResponse(views);
        }
        Set<Long> workspaceIds = memberships.stream().map(WorkspaceMemberEntity::getWorkspaceId)
                .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, WorkspaceEntity> workspacesById = new HashMap<>();
        for (WorkspaceEntity workspace : workspaceRepository.findAllById(workspaceIds)) {
            workspacesById.put(workspace.getId(), workspace);
        }
        for (WorkspaceMemberEntity member : memberships) {
            WorkspaceEntity workspace = workspacesById.get(member.getWorkspaceId());
            if (workspace == null) {
                continue;
            }
            views.add(new ListWorkspaceResponseItem(workspace.getId(), workspace.getName(), member.getRole().name()));
        }
        return new ListWorkspaceResponse(views);
    }

    public void requireRead(Long workspaceId) {
        requireRole(workspaceId, WorkspaceMemberRoleEnum.VIEWER, true);
    }

    public void requireWrite(Long workspaceId) {
        Asserts.isTrue(!SecurityUtils.isAdmin(), AdminErrorCodeEnum.ADMIN_ONLY_VIEW);
        requireRole(workspaceId, WorkspaceMemberRoleEnum.EDITOR, false);
    }

    public void requireOwner(Long workspaceId) {
        boolean isOwner = workspaceRepository.findById(workspaceId)
                .map(workspace -> SecurityUtils.currentUserId().equals(workspace.getUserId())).orElse(false);
        Asserts.isTrue(isOwner, WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
    }

    @Transactional
    public void addMember(Long workspaceId, String username, WorkspaceMemberRoleEnum role) {
        requireOwner(workspaceId);
        WorkspaceMemberRoleEnum workspaceRole = role;
        UserEntity user = Asserts.notNull(userRepository.findByUsername(username),
                UserErrorCodeEnum.USER_NOT_FOUND);
        WorkspaceMemberEntity member = memberRepository.findByWorkspaceIdAndUserId(workspaceId, user.getId())
                .orElseGet(WorkspaceMemberEntity::new);
        member.setWorkspaceId(workspaceId);
        member.setUserId(user.getId());
        member.setRole(workspaceRole);
        memberRepository.save(member);
    }

    @Transactional
    public RenameWorkspaceResponse rename(Long workspaceId, String name) {
        requireOwner(workspaceId);
        WorkspaceEntity workspace = Asserts.notNull(workspaceRepository.findById(workspaceId).orElse(null),
                WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
        workspace.setName(StringUtils.trim(name));
        workspaceRepository.save(workspace);
        return new RenameWorkspaceResponse(new ListWorkspaceResponseItem(workspace.getId(), workspace.getName(), "OWNER"));
    }

    @Transactional(readOnly = true)
    public ListWorkspaceMemberResponse listMembers(Long workspaceId) {
        requireOwner(workspaceId);
        WorkspaceEntity workspace = Asserts.notNull(workspaceRepository.findById(workspaceId).orElse(null),
                WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
        List<WorkspaceMemberEntity> members = memberRepository.findTop200ByWorkspaceId(workspaceId);
        Set<Long> userIds = new LinkedHashSet<>();
        userIds.add(workspace.getUserId());
        members.forEach(member -> userIds.add(member.getUserId()));
        Map<Long, UserEntity> usersById = new HashMap<>();
        for (UserEntity u : userRepository.findAllById(userIds)) {
            usersById.put(u.getId(), u);
        }
        List<ListWorkspaceMemberResponseItem> views = new ArrayList<>();
        UserEntity owner = Asserts.notNull(usersById.get(workspace.getUserId()),
                WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
        views.add(memberView(owner.getId(), owner.getUsername(), owner.getName(), "OWNER"));
        for (WorkspaceMemberEntity m : members) {
            UserEntity u = usersById.get(m.getUserId());
            if (u == null) {
                continue;
            }
            views.add(memberView(u.getId(), u.getUsername(), u.getName(), m.getRole().name()));
        }
        return new ListWorkspaceMemberResponse(views);
    }

    @Transactional
    public void removeMember(Long workspaceId, Long userId) {
        WorkspaceEntity workspace = Asserts.notNull(workspaceRepository.findById(workspaceId).orElse(null),
                WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
        Long currentUserId = SecurityUtils.currentUserId();
        boolean isOwner = currentUserId.equals(workspace.getUserId());
        boolean isSelf = currentUserId.equals(userId);
        Asserts.isTrue(isOwner || isSelf, WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
        Asserts.isTrue(!(isOwner && isSelf), WorkspaceErrorCodeEnum.CANNOT_REMOVE_OWNER);
        memberRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .ifPresent(memberRepository::delete);
    }

    @Transactional
    public void updateMemberRole(Long workspaceId, Long userId, WorkspaceMemberRoleEnum role) {
        requireOwner(workspaceId);
        WorkspaceEntity workspace = Asserts.notNull(workspaceRepository.findById(workspaceId).orElse(null),
                WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
        Asserts.isTrue(!userId.equals(workspace.getUserId()), WorkspaceErrorCodeEnum.CANNOT_REMOVE_OWNER);
        WorkspaceMemberRoleEnum workspaceRole = role;
        WorkspaceMemberEntity member = Asserts.notNull(
                memberRepository.findByWorkspaceIdAndUserId(workspaceId, userId).orElse(null),
                WorkspaceErrorCodeEnum.WORKSPACE_MEMBER_NOT_FOUND);
        member.setRole(workspaceRole);
        memberRepository.save(member);
    }

    @Transactional
    public void transferOwnership(Long workspaceId, String username) {
        requireOwner(workspaceId);
        WorkspaceEntity workspace = Asserts.notNull(workspaceRepository.findById(workspaceId).orElse(null),
                WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
        UserEntity target = Asserts.notNull(userRepository.findByUsername(username),
                UserErrorCodeEnum.USER_NOT_FOUND);
        Long currentUserId = SecurityUtils.currentUserId();
        Asserts.isTrue(!target.getId().equals(currentUserId), WorkspaceErrorCodeEnum.CANNOT_TRANSFER_TO_SELF);
        WorkspaceMemberEntity oldOwnerMember = memberRepository.findByWorkspaceIdAndUserId(workspaceId, currentUserId)
                .orElseGet(WorkspaceMemberEntity::new);
        oldOwnerMember.setWorkspaceId(workspaceId);
        oldOwnerMember.setUserId(currentUserId);
        oldOwnerMember.setRole(WorkspaceMemberRoleEnum.EDITOR);
        memberRepository.save(oldOwnerMember);
        memberRepository.findByWorkspaceIdAndUserId(workspaceId, target.getId())
                .ifPresent(memberRepository::delete);
        workspace.setUserId(target.getId());
        workspaceRepository.save(workspace);
    }

    @Transactional
    public void delete(Long workspaceId) {
        requireOwner(workspaceId);
        WorkspaceEntity workspace = Asserts.notNull(workspaceRepository.findById(workspaceId).orElse(null),
                WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
        List<ServerEntity> servers = serverRepository.findByUserAndStatus(workspaceId, null);
        for (ServerEntity server : servers) {
            List<Long> endpointIds = endpointRepository.findByServerIdOrderByIdDesc(server.getId()).stream()
                    .map(EndpointEntity::getId).toList();
            if (!endpointIds.isEmpty()) {
                sceneRepository.deleteByEndpointIdIn(endpointIds);
            }
            endpointRepository.deleteByServerId(server.getId());
            aiDataCleanupService.deleteByServerId(server.getId());
            serverRepository.deleteById(server.getId());
        }
        for (WorkspaceMemberEntity m : memberRepository.findByWorkspaceId(workspaceId)) {
            memberRepository.delete(m);
        }
        workspaceRepository.delete(workspace);
        afterCommit(() -> {
            for (ServerEntity server : servers) {
                serverManager.stop(server);
                serverManager.destroyCache(server.getId());
            }
        });
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private ListWorkspaceMemberResponseItem memberView(Long userId, String username, String name, String role) {
        return new ListWorkspaceMemberResponseItem(userId, username, name, role);
    }

    private void requireRole(Long workspaceId, WorkspaceMemberRoleEnum required, boolean adminReadBypass) {
        if (adminReadBypass && SecurityUtils.isAdmin()) {
            return;
        }
        boolean isOwner = workspaceRepository.findById(workspaceId)
                .map(workspace -> SecurityUtils.currentUserId().equals(workspace.getUserId())).orElse(false);
        if (isOwner) {
            return;
        }
        WorkspaceMemberEntity member = Asserts.notNull(
                memberRepository.findByWorkspaceIdAndUserId(workspaceId, SecurityUtils.currentUserId()).orElse(null),
                WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
        Asserts.isTrue(member.getRole().allows(required), WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
    }
}
