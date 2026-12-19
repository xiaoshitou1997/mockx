package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.WorkspaceMemberEntity;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.repository.WorkspaceMemberRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.service.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * M2 管理端工作区归属转移的校验分支：目标不存在（404）/DISABLED（409）/
 * 成功路径（归属更新 + 管理域审计 ADMIN_TRANSFER_WORKSPACE）。
 */
@ExtendWith(MockitoExtension.class)
class AdminWorkspaceServiceTest {

    @Mock WorkspaceRepository workspaceRepository;
    @Mock UserRepository userRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock WorkspaceService workspaceService;
    @Mock ServerRepository serverRepository;
    @Mock WorkspaceMemberRepository memberRepository;
    @Mock ServerService serverService;

    private AdminWorkspaceService service;

    @BeforeEach
    void setUp() {
        AuditLogService auditLogService = new AuditLogService(auditLogRepository, workspaceService);
        service = new AdminWorkspaceService(workspaceRepository, userRepository, auditLogService,
                serverRepository, memberRepository, serverService);
        authenticate();
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void transferRejectsMissingWorkspace() {
        when(workspaceRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(404L, 2L))
                .isInstanceOfSatisfying(ServiceException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND));
        verify(workspaceRepository, never()).save(any());
        verify(auditLogRepository, never()).save(any());
    }

    @Test
    void transferRejectsMissingTargetUser() {
        WorkspaceEntity workspace = workspace(7L, 1L);
        when(workspaceRepository.findById(7L)).thenReturn(Optional.of(workspace));
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(7L, 99L))
                .isInstanceOfSatisfying(ServiceException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCodeEnum.USER_NOT_FOUND));
        verify(workspaceRepository, never()).save(any());
        verify(auditLogRepository, never()).save(any());
    }

    @Test
    void transferRejectsDisabledTargetUserWithConflict() {
        WorkspaceEntity workspace = workspace(7L, 1L);
        when(workspaceRepository.findById(7L)).thenReturn(Optional.of(workspace));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(2L, UserStatusEnum.DISABLED)));

        assertThatThrownBy(() -> service.transfer(7L, 2L))
                .isInstanceOfSatisfying(ServiceException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AdminErrorCodeEnum.ADMIN_TRANSFER_TARGET_DISABLED));
        verify(workspaceRepository, never()).save(any());
        verify(auditLogRepository, never()).save(any());
    }

    @Test
    void transferUpdatesOwnershipAndRecordsWorkspaceScopedAdminAudit() {
        WorkspaceEntity workspace = workspace(7L, 1L);
        when(workspaceRepository.findById(7L)).thenReturn(Optional.of(workspace));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(2L, UserStatusEnum.ENABLED)));

        service.transfer(7L, 2L);

        ArgumentCaptor<WorkspaceEntity> workspaceCaptor = ArgumentCaptor.forClass(WorkspaceEntity.class);
        verify(workspaceRepository).save(workspaceCaptor.capture());
        assertThat(workspaceCaptor.getValue().getUserId()).isEqualTo(2L);

        ArgumentCaptor<AuditLogEntity> auditCaptor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        assertThat(auditCaptor.getValue().getWorkspaceId()).isEqualTo(7L);
        assertThat(auditCaptor.getValue().getAction()).isEqualTo(AuditActionEnum.ADMIN_TRANSFER_WORKSPACE);
        assertThat(auditCaptor.getValue().getResourceType()).isEqualTo(AuditResourceTypeEnum.WORKSPACE);
        assertThat(auditCaptor.getValue().getResourceId()).isEqualTo(7L);
        assertThat(auditCaptor.getValue().getResourceName()).isEqualTo("orders-ws");
        assertThat(auditCaptor.getValue().getActorId()).isEqualTo(1L);
    }

    @Test
    void adminDeleteCascadesAndAudits() {
        WorkspaceEntity workspace = workspace(7L, 1L);
        when(workspaceRepository.findById(7L)).thenReturn(Optional.of(workspace));
        ServerEntity server = new ServerEntity();
        server.setId(11L);
        when(serverRepository.findByUserAndStatus(7L, null)).thenReturn(Collections.singletonList(server));
        when(memberRepository.findByWorkspaceId(7L)).thenReturn(Collections.emptyList());

        service.adminDelete(7L);

        verify(serverService).adminDelete(11L);
        verify(workspaceRepository).delete(workspace);
        ArgumentCaptor<AuditLogEntity> audit = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepository).save(audit.capture());
        assertThat(audit.getValue().getAction()).isEqualTo(AuditActionEnum.ADMIN_DELETE_WORKSPACE);
    }

    @Test
    void adminDeleteRejectsMissingWorkspace() {
        when(workspaceRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.adminDelete(404L))
                .isInstanceOfSatisfying(ServiceException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND));
        verify(serverService, never()).adminDelete(any());
        verify(auditLogRepository, never()).save(any());
    }

    private WorkspaceEntity workspace(long id, long ownerId) {
        WorkspaceEntity workspace = new WorkspaceEntity();
        workspace.setId(id);
        workspace.setName("orders-ws");
        workspace.setUserId(ownerId);
        return workspace;
    }

    private UserEntity user(long id, UserStatusEnum status) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setUsername("alice");
        user.setStatus(status);
        return user;
    }

    private void authenticate() {
        UserPrincipal principal = new UserPrincipal(1L, "admin", "SUPER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }
}
