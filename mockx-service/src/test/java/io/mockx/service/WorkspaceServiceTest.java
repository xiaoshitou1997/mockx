package io.mockx.service;

import io.mockx.dto.workspace.WorkspaceView;
import io.mockx.entity.UserEntity;
import io.mockx.entity.WorkspaceEntity;
import io.mockx.entity.WorkspaceMemberEntity;
import io.mockx.enums.WorkspaceMemberRole;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.repository.UserRepository;
import io.mockx.repository.WorkspaceMemberRepository;
import io.mockx.repository.WorkspaceRepository;
import io.mockx.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceTest {

    @Mock WorkspaceRepository workspaceRepository;
    @Mock WorkspaceMemberRepository memberRepository;
    @Mock UserRepository userRepository;
    @Mock ServerRepository serverRepository;
    @Mock EndpointRepository endpointRepository;
    @Mock SceneRepository sceneRepository;
    @Mock ServerManager serverManager;
    @Mock AiDataCleanupService aiDataCleanupService;

    private WorkspaceService service() {
        return new WorkspaceService(workspaceRepository, memberRepository, userRepository,
                serverRepository, endpointRepository, sceneRepository, serverManager, aiDataCleanupService);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(long userId, boolean admin) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new UserPrincipal(userId, "u" + userId, admin ? "ADMIN" : "USER"),
                        null, Collections.emptyList()));
    }

    private WorkspaceEntity ownedWorkspace(long id, long ownerUserId) {
        WorkspaceEntity w = new WorkspaceEntity();
        w.setId(id); w.setName("ws"); w.setUserId(ownerUserId);
        return w;
    }

    @Test
    void createRejectsAdmin() {
        // 2026-09-20 裁决：admin 为纯管理角色，不创建业务工作区
        authenticate(1L, true);
        ServiceException e = assertThrows(ServiceException.class, () -> service().create("admin-ws"));
        assertEquals(MockxErrorCodeEnum.ADMIN_CANNOT_CREATE_WORKSPACE, e.getErrorCode());
    }

    @Test
    void createRejectsBlankName() {
        authenticate(2L, false);
        ServiceException e = assertThrows(ServiceException.class, () -> service().create("   "));
        assertEquals(MockxErrorCodeEnum.WORKSPACE_NAME_EMPTY, e.getErrorCode());
    }

    @Test
    void createSavesTrimmedWorkspace() {
        authenticate(2L, false);
        when(workspaceRepository.save(any(WorkspaceEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        WorkspaceView w = service().create("  my-ws  ");

        assertEquals("my-ws", w.getName());
        assertEquals("OWNER", w.getRole());
        // 所有者归属在落库实体上：捕获 save 实体验证 userId
        org.mockito.ArgumentCaptor<WorkspaceEntity> captor = org.mockito.ArgumentCaptor.forClass(WorkspaceEntity.class);
        org.mockito.Mockito.verify(workspaceRepository).save(captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(2L, captor.getValue().getUserId());
    }

    @Test
    void requireOwnerRejectsNonOwnerAdmin() {
        // 2026-09-20 裁决：requireOwner 只认所有权，admin 非所有者一律拒绝
        authenticate(1L, true);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 2L)));
        ServiceException e = assertThrows(ServiceException.class, () -> service().requireOwner(5L));
        assertEquals(MockxErrorCodeEnum.WORKSPACE_FORBIDDEN, e.getErrorCode());
    }

    @Test
    void requireOwnerRejectsNonOwner() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        ServiceException e = assertThrows(ServiceException.class, () -> service().requireOwner(5L));
        assertEquals(MockxErrorCodeEnum.WORKSPACE_FORBIDDEN, e.getErrorCode());
    }

    @Test
    void requireOwnerPassesForOwner() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        service().requireOwner(5L);
    }

    @Test
    void requireWriteRejectsAdminEvenAsMember() {
        // 2026-09-20 裁决：admin 只读，即使被加为工作区成员也不可写
        authenticate(1L, true);
        ServiceException e = assertThrows(ServiceException.class, () -> service().requireWrite(5L));
        assertEquals(MockxErrorCodeEnum.ADMIN_ONLY_VIEW, e.getErrorCode());
    }

    @Test
    void requireWriteRejectsViewerMember() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setRole(WorkspaceMemberRole.VIEWER);
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 9L)).thenReturn(Optional.of(member));
        ServiceException e = assertThrows(ServiceException.class, () -> service().requireWrite(5L));
        assertEquals(MockxErrorCodeEnum.WORKSPACE_FORBIDDEN, e.getErrorCode());
    }

    @Test
    void requireWritePassesForEditorMember() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setRole(WorkspaceMemberRole.EDITOR);
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 9L)).thenReturn(Optional.of(member));
        service().requireWrite(5L);
    }

    @Test
    void requireReadRejectsNonMember() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 9L)).thenReturn(Optional.empty());
        ServiceException e = assertThrows(ServiceException.class, () -> service().requireRead(5L));
        assertEquals(MockxErrorCodeEnum.WORKSPACE_FORBIDDEN, e.getErrorCode());
    }

    @Test
    void requireReadPassesForAdmin() {
        authenticate(1L, true);
        service().requireRead(5L);
    }

    @Test
    void addMemberRejectsInvalidRole() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        ServiceException e = assertThrows(ServiceException.class, () -> service().addMember(5L, "bob", "SUPERUSER"));
        assertEquals(MockxErrorCodeEnum.INVALID_WORKSPACE_ROLE, e.getErrorCode());
    }

    @Test
    void addMemberRejectsUnknownUser() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        when(userRepository.findByUsername("ghost")).thenReturn(null);
        ServiceException e = assertThrows(ServiceException.class, () -> service().addMember(5L, "ghost", "EDITOR"));
        assertEquals(MockxErrorCodeEnum.USER_NOT_FOUND, e.getErrorCode());
    }

    @Test
    void addMemberSavesNewMember() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        UserEntity u = new UserEntity(); u.setId(7L); u.setUsername("bob");
        when(userRepository.findByUsername("bob")).thenReturn(u);
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 7L)).thenReturn(Optional.empty());

        service().addMember(5L, "bob", "VIEWER");

        verify(memberRepository).save(any(WorkspaceMemberEntity.class));
    }

    @Test
    void renameRejectsBlankName() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        ServiceException e = assertThrows(ServiceException.class, () -> service().rename(5L, ""));
        assertEquals(MockxErrorCodeEnum.WORKSPACE_NAME_EMPTY, e.getErrorCode());
    }

    @Test
    void renameSavesTrimmed() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        when(workspaceRepository.save(any(WorkspaceEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        WorkspaceView w = service().rename(5L, "  new-name  ");

        assertEquals("new-name", w.getName());
        assertEquals("OWNER", w.getRole());
    }

    @Test
    void removeMemberRejectsNonOwnerNonSelf() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        ServiceException e = assertThrows(ServiceException.class, () -> service().removeMember(5L, 7L));
        assertEquals(MockxErrorCodeEnum.WORKSPACE_FORBIDDEN, e.getErrorCode());
    }

    @Test
    void removeMemberRejectsOwnerRemovingSelf() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        ServiceException e = assertThrows(ServiceException.class, () -> service().removeMember(5L, 1L));
        assertEquals(MockxErrorCodeEnum.CANNOT_REMOVE_OWNER, e.getErrorCode());
    }

    @Test
    void removeMemberDeletesWhenSelfLeaves() {
        authenticate(7L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 7L)).thenReturn(Optional.of(member));

        service().removeMember(5L, 7L);

        verify(memberRepository).delete(member);
    }

    @Test
    void transferOwnershipRejectsSelf() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        UserEntity target = new UserEntity(); target.setId(1L);
        when(userRepository.findByUsername("u1")).thenReturn(target);
        ServiceException e = assertThrows(ServiceException.class, () -> service().transferOwnership(5L, "u1"));
        assertEquals(MockxErrorCodeEnum.CANNOT_TRANSFER_TO_SELF, e.getErrorCode());
    }

    @Test
    void transferOwnershipSucceeds() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        UserEntity target = new UserEntity(); target.setId(8L);
        when(userRepository.findByUsername("carol")).thenReturn(target);
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 1L)).thenReturn(Optional.empty());
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 8L)).thenReturn(Optional.of(new WorkspaceMemberEntity()));
        when(workspaceRepository.save(any(WorkspaceEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        service().transferOwnership(5L, "carol");

        verify(memberRepository).save(any(WorkspaceMemberEntity.class));
        verify(workspaceRepository).save(any(WorkspaceEntity.class));
    }

    @Test
    void mineCombinesOwnedAndMemberWorkspaces() {
        authenticate(1L, false);
        when(workspaceRepository.findByUserId(1L)).thenReturn(Collections.singletonList(ownedWorkspace(5L, 1L)));
        WorkspaceMemberEntity m = new WorkspaceMemberEntity();
        m.setWorkspaceId(6L); m.setRole(WorkspaceMemberRole.VIEWER);
        when(memberRepository.findByUserId(1L)).thenReturn(Collections.singletonList(m));
        when(workspaceRepository.findById(6L)).thenReturn(Optional.of(ownedWorkspace(6L, 2L)));

        List<WorkspaceView> views = service().mine();

        assertEquals(2, views.size());
    }
}