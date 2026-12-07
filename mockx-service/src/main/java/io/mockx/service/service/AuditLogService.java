package io.mockx.service.service;

import io.mockx.common.web.Page;
import io.mockx.common.util.PageUtils;
import io.mockx.service.response.audit.ListAuditLogResponseItem;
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
    public Page<ListAuditLogResponseItem> page(Long workspaceId, long page, long size, AuditActionEnum action,
                                         AuditResourceTypeEnum resourceType, String keyword) {
        Asserts.isTrue(workspaceId != null || SecurityUtils.isAdmin(), WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        if (workspaceId != null) {
            workspaceService.requireRead(workspaceId);
        }
        Pageable pageable = PageUtils.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        var result = auditLogRepository.findPage(workspaceId, action, resourceType,
                StringUtils.trimToNull(keyword), pageable);
        List<ListAuditLogResponseItem> records = result.getContent().stream().map(this::toResponse).collect(Collectors.toList());
        return new Page<>(records, result.getTotalElements());
    }

    private ListAuditLogResponseItem toResponse(AuditLogEntity audit) {
        return new ListAuditLogResponseItem(audit.getId(), audit.getWorkspaceId(), audit.getActorId(), audit.getActorName(),
                audit.getAction(), audit.getResourceType(), audit.getResourceId(), audit.getResourceName(),
                audit.getCreatedAt());
    }
}
