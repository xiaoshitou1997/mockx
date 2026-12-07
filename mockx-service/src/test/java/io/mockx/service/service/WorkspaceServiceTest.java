package io.mockx.service.service;

import io.mockx.service.response.workspace.RenameWorkspaceResponse;
import io.mockx.service.response.workspace.CreateWorkspaceResponse;
import io.mockx.service.request.workspace.CreateWorkspaceRequest;
import io.mockx.service.request.workspace.RenameWorkspaceRequest;
import io.mockx.service.response.workspace.ListWorkspaceResponseItem;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.WorkspaceMemberEntity;
import io.mockx.service.enums.WorkspaceMemberRoleEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.repository.WorkspaceMemberRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

import java.util.List;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.AiDataCleanupService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.WorkspaceService;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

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
        authenticate(1L, true);
        ServiceException e = catchThrowableOfType(() -> service().create("admin-ws"), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(AdminErrorCodeEnum.ADMIN_CANNOT_CREATE_WORKSPACE);
    }

    @Test
    void createCarrierRejectsBlankName() {
        CreateWorkspaceRequest request = new CreateWorkspaceRequest();
        request.setName("   ");

        assertThat(VALIDATOR.validate(request)).isNotEmpty();
    }

    @Test
    void createSavesTrimmedWorkspace() {
        authenticate(2L, false);
        when(workspaceRepository.save(any(WorkspaceEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateWorkspaceResponse w = service().create("  my-ws  ");

        assertThat(w.getName()).isEqualTo("my-ws");
        assertThat(w.getRole()).isEqualTo("OWNER");
        org.mockito.ArgumentCaptor<WorkspaceEntity> captor = org.mockito.ArgumentCaptor.forClass(WorkspaceEntity.class);
        org.mockito.Mockito.verify(workspaceRepository).save(captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(2L, captor.getValue().getUserId());
    }

    @Test
    void requireOwnerRejectsNonOwnerAdmin() {
        authenticate(1L, true);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 2L)));
        ServiceException e = catchThrowableOfType(() -> service().requireOwner(5L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
    }

    @Test
    void requireOwnerRejectsNonOwner() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        ServiceException e = catchThrowableOfType(() -> service().requireOwner(5L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
    }

    @Test
    void requireOwnerPassesForOwner() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        service().requireOwner(5L);
    }

    @Test
    void requireWriteRejectsAdminEvenAsMember() {
        authenticate(1L, true);
        ServiceException e = catchThrowableOfType(() -> service().requireWrite(5L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(AdminErrorCodeEnum.ADMIN_ONLY_VIEW);
    }

    @Test
    void requireWriteRejectsViewerMember() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setRole(WorkspaceMemberRoleEnum.VIEWER);
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 9L)).thenReturn(Optional.of(member));
        ServiceException e = catchThrowableOfType(() -> service().requireWrite(5L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
    }

    @Test
    void requireWritePassesForEditorMember() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setRole(WorkspaceMemberRoleEnum.EDITOR);
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 9L)).thenReturn(Optional.of(member));
        service().requireWrite(5L);
    }

    @Test
    void requireReadRejectsNonMember() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 9L)).thenReturn(Optional.empty());
        ServiceException e = catchThrowableOfType(() -> service().requireRead(5L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
    }

    @Test
    void requireReadPassesForAdmin() {
        authenticate(1L, true);
        service().requireRead(5L);
    }

    @Test
    void memberRoleDomainIsClosed() {
        assertThat(WorkspaceMemberRoleEnum.values())
                .containsExactlyInAnyOrder(WorkspaceMemberRoleEnum.EDITOR, WorkspaceMemberRoleEnum.VIEWER);
    }

    @Test
    void addMemberRejectsUnknownUser() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        when(userRepository.findByUsername("ghost")).thenReturn(null);
        ServiceException e = catchThrowableOfType(() -> service().addMember(5L, "ghost", WorkspaceMemberRoleEnum.EDITOR), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(UserErrorCodeEnum.USER_NOT_FOUND);
    }

    @Test
    void addMemberSavesNewMember() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        UserEntity u = new UserEntity(); u.setId(7L); u.setUsername("bob");
        when(userRepository.findByUsername("bob")).thenReturn(u);
        when(memberRepository.findByWorkspaceIdAndUserId(5L, 7L)).thenReturn(Optional.empty());

        service().addMember(5L, "bob", WorkspaceMemberRoleEnum.VIEWER);

        verify(memberRepository).save(any(WorkspaceMemberEntity.class));
    }

    @Test
    void renameCarrierRejectsBlankName() {
        RenameWorkspaceRequest request = new RenameWorkspaceRequest();
        request.setName("");

        assertThat(VALIDATOR.validate(request)).isNotEmpty();
    }

    @Test
    void renameSavesTrimmed() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        when(workspaceRepository.save(any(WorkspaceEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        RenameWorkspaceResponse w = service().rename(5L, "  new-name  ");

        assertThat(w.getName()).isEqualTo("new-name");
        assertThat(w.getRole()).isEqualTo("OWNER");
    }

    @Test
    void removeMemberRejectsNonOwnerNonSelf() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        ServiceException e = catchThrowableOfType(() -> service().removeMember(5L, 7L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
    }

    @Test
    void removeMemberRejectsOwnerRemovingSelf() {
        authenticate(1L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));
        ServiceException e = catchThrowableOfType(() -> service().removeMember(5L, 1L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.CANNOT_REMOVE_OWNER);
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
        ServiceException e = catchThrowableOfType(() -> service().transferOwnership(5L, "u1"), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.CANNOT_TRANSFER_TO_SELF);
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
    void deleteCascadesServersAndStopsThemAfterwards() {
        authenticate(1L, false);
        WorkspaceEntity workspace = ownedWorkspace(5L, 1L);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(workspace));
        io.mockx.service.entity.ServerEntity server = new io.mockx.service.entity.ServerEntity();
        server.setId(9L);
        when(serverRepository.findByUserAndStatus(org.mockito.ArgumentMatchers.eq(5L),
                org.mockito.ArgumentMatchers.isNull()))
                .thenReturn(java.util.List.of(server));
        io.mockx.service.entity.EndpointEntity endpoint = new io.mockx.service.entity.EndpointEntity();
        endpoint.setId(11L);
        when(endpointRepository.findByServerIdOrderByIdDesc(9L)).thenReturn(java.util.List.of(endpoint));
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        when(memberRepository.findByWorkspaceId(5L)).thenReturn(java.util.List.of(member));

        service().delete(5L);

        verify(sceneRepository).deleteByEndpointIdIn(java.util.List.of(11L));
        verify(endpointRepository).deleteByServerId(9L);
        verify(aiDataCleanupService).deleteByServerId(9L);
        verify(serverRepository).deleteById(9L);
        verify(memberRepository).delete(member);
        verify(workspaceRepository).delete(workspace);
        verify(serverManager).stop(server);
        verify(serverManager).destroyCache(9L);
    }

    @Test
    void deleteRejectsNonOwner() {
        authenticate(9L, false);
        when(workspaceRepository.findById(5L)).thenReturn(Optional.of(ownedWorkspace(5L, 1L)));

        ServiceException e = catchThrowableOfType(() -> service().delete(5L), ServiceException.class);

        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_FORBIDDEN);
        verify(workspaceRepository, never()).delete(any(WorkspaceEntity.class));
    }

    @Test
    void mineCombinesOwnedAndMemberWorkspaces() {
        authenticate(1L, false);
        when(workspaceRepository.findTop200ByUserId(1L)).thenReturn(Collections.singletonList(ownedWorkspace(5L, 1L)));
        WorkspaceMemberEntity m = new WorkspaceMemberEntity();
        m.setWorkspaceId(6L); m.setRole(WorkspaceMemberRoleEnum.VIEWER);
        when(memberRepository.findTop200ByUserId(1L)).thenReturn(Collections.singletonList(m));
        when(workspaceRepository.findAllById(Set.of(6L)))
                .thenReturn(Collections.singletonList(ownedWorkspace(6L, 2L)));

        List<ListWorkspaceResponseItem> views = service().listMine().getItems();

        assertThat(views.size()).isEqualTo(2);
    }
}
