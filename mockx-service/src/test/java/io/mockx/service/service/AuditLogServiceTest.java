package io.mockx.service.service;

import io.mockx.common.web.PageResp;
import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.response.audit.PageAuditLogItem;
import io.mockx.service.service.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 审计服务单测（V35/方案 E 契约：事件目录单一身份 + 用户面 BUSINESS 可见性边界）。 */
@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock AuditLogRepository auditLogRepository;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void recordRegisterStoresActorAndEvent() {
        AuditLogService service = new AuditLogService(auditLogRepository);

        service.recordRegister(5L, "bob");

        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getActorId()).isEqualTo(5L);
        assertThat(captor.getValue().getActorName()).isEqualTo("bob");
        assertThat(captor.getValue().getEvent()).isEqualTo(AuditEventEnum.USER_REGISTER);
    }

    @Test
    void pageMapsEventWithCategoryAndResourceDerivation() {
        authenticate();
        AuditLogService service = new AuditLogService(auditLogRepository);
        AuditLogEntity audit = new AuditLogEntity();
        audit.setId(1L);
        audit.setActorId(2L);
        audit.setActorName("alice");
        audit.setEvent(AuditEventEnum.SERVER_UPDATE);
        audit.setCreatedAt(Instant.now());
        when(auditLogRepository.findPage(eq(2L), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(Collections.singletonList(audit)));

        // eventKeyword 两侧空白由服务层 trimToNull 收敛；category/resource 是事件元数据派生字段
        PageResp<PageAuditLogItem> result = service.page(1, 20, " SERVER ", null, null, null);

        assertThat(result.getItems()).hasSize(1);
        assertThat(result.getItems().get(0).getEvent()).isEqualTo(AuditEventEnum.SERVER_UPDATE);
        assertThat(result.getItems().get(0).getCategory()).isEqualTo("BUSINESS");
        assertThat(result.getItems().get(0).getResource()).isEqualTo("SERVER");
    }

    private void authenticate() {
        UserPrincipal principal = new UserPrincipal(2L, "alice", "USER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }
}
