package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import io.mockx.service.entity.AnnouncementEntity;
import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.service.exception.AnnouncementErrorCodeEnum;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.repository.AnnouncementRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.request.admin.AdminSaveAnnouncementReq;
import io.mockx.service.response.announcement.ActiveAnnouncementItem;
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

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * M2 公告服务切片：创建/删除落管理域审计（workspace_id 为 NULL），更新核销存在性。
 */
@ExtendWith(MockitoExtension.class)
class AnnouncementServiceTest {

    @Mock AnnouncementRepository announcementRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock WorkspaceService workspaceService;

    private AnnouncementService service;

    @BeforeEach
    void setUp() {
        AuditLogService auditLogService = new AuditLogService(auditLogRepository, workspaceService);
        service = new AnnouncementService(announcementRepository, auditLogService);
        authenticate();
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createPersistsAndRecordsPlatformLevelAuditWithoutWorkspace() {
        AdminSaveAnnouncementReq request = new AdminSaveAnnouncementReq("维护窗口", "周六 02:00-04:00", true);
        when(announcementRepository.save(any())).thenAnswer(invocation -> {
            AnnouncementEntity saved = invocation.getArgument(0);
            saved.setId(5L);
            return saved;
        });

        service.create(request);

        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getWorkspaceId()).isNull();
        assertThat(captor.getValue().getAction()).isEqualTo(AuditActionEnum.ADMIN_UPSERT_ANNOUNCEMENT);
        assertThat(captor.getValue().getResourceType()).isEqualTo(AuditResourceTypeEnum.ANNOUNCEMENT);
        assertThat(captor.getValue().getResourceId()).isEqualTo(5L);
        assertThat(captor.getValue().getResourceName()).isEqualTo("维护窗口");
    }

    @Test
    void updateRejectsMissingAnnouncement() {
        when(announcementRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(404L,
                new AdminSaveAnnouncementReq("t", "c", true)))
                .isInstanceOfSatisfying(ServiceException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AnnouncementErrorCodeEnum.ANNOUNCEMENT_NOT_FOUND));
        verify(auditLogRepository, never()).save(any());
    }

    @Test
    void deleteRecordsAdminDeleteAudit() {
        AnnouncementEntity announcement = new AnnouncementEntity();
        announcement.setId(5L);
        announcement.setTitle("维护窗口");
        when(announcementRepository.findById(5L)).thenReturn(Optional.of(announcement));

        service.delete(5L);

        verify(announcementRepository).delete(announcement);
        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo(AuditActionEnum.ADMIN_DELETE_ANNOUNCEMENT);
        assertThat(captor.getValue().getResourceId()).isEqualTo(5L);
    }

    @Test
    void activeMapsEnabledEntitiesOnly() {
        AnnouncementEntity announcement = new AnnouncementEntity();
        announcement.setId(3L);
        announcement.setTitle("升级通知");
        announcement.setContent("明日升级");
        announcement.setEnabled(true);
        announcement.setCreatedAt(Instant.parse("2026-12-18T08:00:00Z"));
        when(announcementRepository.findTop10ByEnabledTrueOrderByIdDesc())
                .thenReturn(List.of(announcement));

        List<ActiveAnnouncementItem> items = service.active();

        assertThat(items).hasSize(1);
        assertThat(items.get(0).id()).isEqualTo(3L);
        assertThat(items.get(0).title()).isEqualTo("升级通知");
        assertThat(items.get(0).createdAt()).isEqualTo(Instant.parse("2026-12-18T08:00:00Z"));
    }

    private void authenticate() {
        UserPrincipal principal = new UserPrincipal(1L, "admin", "SUPER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }
}
