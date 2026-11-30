package io.mockx.service;

import io.mockx.common.web.Page;
import io.mockx.util.PageUtils;
import io.mockx.dto.audit.ListAuditLogRow;
import io.mockx.entity.AuditLogEntity;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.common.error.Asserts;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.AuditLogRepository;
import io.mockx.security.SecurityUtils;
import io.mockx.security.UserPrincipal;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final WorkspaceService workspaceService;

    public AuditLogService(AuditLogRepository auditLogRepository, WorkspaceService workspaceService) {
        this.auditLogRepository = auditLogRepository;
        this.workspaceService = workspaceService;
    }

    public void record(Long workspaceId, AuditAction action, AuditResourceType resourceType,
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
    public Page<ListAuditLogRow> page(Long workspaceId, long page, long size, AuditAction action,
                                         AuditResourceType resourceType, String keyword) {
        Asserts.isTrue(workspaceId != null || SecurityUtils.isAdmin(), MockxErrorCodeEnum.WORKSPACE_REQUIRED);
        if (workspaceId != null) {
            workspaceService.requireRead(workspaceId);
        }
        Pageable pageable = PageUtils.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        var result = auditLogRepository.findPage(workspaceId, action, resourceType,
                StringUtils.trimToNull(keyword), pageable);
        List<ListAuditLogRow> records = result.getContent().stream().map(this::toResponse).collect(Collectors.toList());
        return new Page<>(records, result.getTotalElements());
    }

    private ListAuditLogRow toResponse(AuditLogEntity audit) {
        return new ListAuditLogRow(audit.getId(), audit.getWorkspaceId(), audit.getActorId(), audit.getActorName(),
                audit.getAction(), audit.getResourceType(), audit.getResourceId(), audit.getResourceName(),
                audit.getCreatedAt());
    }
}
