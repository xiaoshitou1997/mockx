package io.mockx.service.service;

import io.mockx.common.web.PageResp;
import io.mockx.service.response.audit.PageAuditLogItem;
import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.service.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.AuditLogService;
import io.mockx.service.service.WorkspaceService;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock AuditLogRepository auditLogRepository;
    @Mock WorkspaceService workspaceService;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void recordStoresActorAndResourceSnapshots() {
        authenticate();
        AuditLogService service = new AuditLogService(auditLogRepository, workspaceService);

        service.record(5L, AuditActionEnum.DELETE, AuditResourceTypeEnum.SERVER, 9L, "retired-api");

        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getActorId()).isEqualTo(2L);
        assertThat(captor.getValue().getActorName()).isEqualTo("alice");
        assertThat(captor.getValue().getResourceName()).isEqualTo("retired-api");
    }

    @Test
    void pageIsWorkspaceScopedAndMapsTypedFilters() {
        authenticate();
        AuditLogService service = new AuditLogService(auditLogRepository, workspaceService);
        PageRequest pageable = PageRequest.of(0, 20,
                JpaSort.unsafe(Sort.Direction.DESC, "a.\"created_at\"", "a.\"id\""));
        AuditLogEntity audit = new AuditLogEntity();
        audit.setId(1L);
        audit.setWorkspaceId(5L);
        audit.setActorId(2L);
        audit.setActorName("alice");
        audit.setAction(AuditActionEnum.UPDATE);
        audit.setResourceType(AuditResourceTypeEnum.ENDPOINT);
        audit.setResourceId(7L);
        audit.setResourceName("orders");
        audit.setCreatedAt(Instant.now());
        when(auditLogRepository.findPage(5L, AuditActionEnum.UPDATE.name(), AuditResourceTypeEnum.ENDPOINT.name(),
                "orders", pageable)).thenReturn(new PageImpl<>(Collections.singletonList(audit), pageable, 1));

        PageResp<PageAuditLogItem> result = service.page(5L, 1, 20, AuditActionEnum.UPDATE,
                AuditResourceTypeEnum.ENDPOINT, " orders ");

        verify(workspaceService).requireRead(5L);
        assertThat(result.getItems().get(0).getResourceName()).isEqualTo("orders");
    }

    private void authenticate() {
        UserPrincipal principal = new UserPrincipal(2L, "alice", "USER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }
}
