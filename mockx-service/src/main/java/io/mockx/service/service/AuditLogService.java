package io.mockx.service.service;

import io.mockx.common.web.PageResp;
import io.mockx.common.util.PageUtils;
import io.mockx.service.response.audit.PageAuditLogItem;
import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.enums.AuditActionEnum;
import io.mockx.service.enums.AuditResourceTypeEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.security.SecurityUtils;
import io.mockx.service.security.UserPrincipal;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;

import io.mockx.service.service.WorkspaceService;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final WorkspaceService workspaceService;

    public AuditLogService(AuditLogRepository auditLogRepository, WorkspaceService workspaceService) {
        this.auditLogRepository = auditLogRepository;
        this.workspaceService = workspaceService;
    }

    public void record(Long workspaceId, AuditActionEnum action, AuditResourceTypeEnum resourceType,
                       Long resourceId, String resourceName) {
        UserPrincipal actor = SecurityUtils.current();
        AuditLogEntity audit = new AuditLogEntity();
        audit.setWorkspaceId(workspaceId);
        audit.setActorId(actor.getUserId());
        audit.setActorName(actor.getUsername());
        audit.setAction(action);
        audit.setResourceType(resourceType);
        audit.setResourceId(resourceId);
        audit.setResourceName(resourceName);
        auditLogRepository.save(audit);
    }

    @Transactional(readOnly = true)
    public PageResp<PageAuditLogItem> page(Long workspaceId, long page, long size, AuditActionEnum action,
                                         AuditResourceTypeEnum resourceType, String keyword) {
        Asserts.isTrue(workspaceId != null || SecurityUtils.isAdmin(), WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        if (workspaceId != null) {
            workspaceService.requireRead(workspaceId);
        }
        // native 查询：排序用 JpaSort.unsafe 原样列片段；枚举参数一律 String（native ordinal 绑定会撞 CHECK）
        Pageable pageable = PageUtils.of(page, size,
                JpaSort.unsafe(Sort.Direction.DESC, "a.\"created_at\"", "a.\"id\""));
        var result = auditLogRepository.findPage(workspaceId,
                action == null ? null : action.name(),
                resourceType == null ? null : resourceType.name(),
                StringUtils.trimToNull(keyword), pageable);
        return PageResp.of(result, this::toResponse);
    }

    private PageAuditLogItem toResponse(AuditLogEntity audit) {
        return new PageAuditLogItem(audit.getId(), audit.getWorkspaceId(), audit.getActorId(), audit.getActorName(),
                audit.getAction(), audit.getResourceType(), audit.getResourceId(), audit.getResourceName(),
                audit.getCreatedAt());
    }
}
