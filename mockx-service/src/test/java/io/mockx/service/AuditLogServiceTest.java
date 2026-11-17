package io.mockx.service;

import io.mockx.dto.PageResult;
import io.mockx.dto.audit.AuditLogView;
import io.mockx.entity.AuditLogEntity;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.repository.AuditLogRepository;
import io.mockx.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

        service.record(5L, AuditAction.DELETE, AuditResourceType.SERVER, 9L, "retired-api");

        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepository).save(captor.capture());
        assertEquals(2L, captor.getValue().getActorId());
        assertEquals("alice", captor.getValue().getActorName());
        assertEquals("retired-api", captor.getValue().getResourceName());
    }

    @Test
    void pageIsWorkspaceScopedAndMapsTypedFilters() {
        authenticate();
        AuditLogService service = new AuditLogService(auditLogRepository, workspaceService);
        PageRequest pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt")
                .and(Sort.by(Sort.Direction.DESC, "id")));
        AuditLogEntity audit = new AuditLogEntity();
        audit.setId(1L);
        audit.setWorkspaceId(5L);
        audit.setActorId(2L);
        audit.setActorName("alice");
        audit.setAction(AuditAction.UPDATE);
        audit.setResourceType(AuditResourceType.ENDPOINT);
        audit.setResourceId(7L);
        audit.setResourceName("orders");
        audit.setCreatedAt(LocalDateTime.now());
        when(auditLogRepository.findPage(5L, AuditAction.UPDATE, AuditResourceType.ENDPOINT,
                "orders", pageable)).thenReturn(new PageImpl<>(Collections.singletonList(audit), pageable, 1));

        PageResult<AuditLogView> result = service.page(5L, 1, 20, AuditAction.UPDATE,
                AuditResourceType.ENDPOINT, " orders ");

        verify(workspaceService).requireRead(5L);
        assertEquals("orders", result.getRecords().get(0).getResourceName());
    }

    private void authenticate() {
        UserPrincipal principal = new UserPrincipal(2L, "alice", "USER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }
}
