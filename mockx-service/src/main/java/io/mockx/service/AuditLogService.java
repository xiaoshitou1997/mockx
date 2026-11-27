package io.mockx.service;

import io.mockx.common.web.Page;
import io.mockx.util.PageUtils;
import io.mockx.dto.audit.AuditLogView;
import io.mockx.entity.AuditLogEntity;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.AuditLogRepository;
import io.mockx.security.SecurityUtils;
import io.mockx.security.UserPrincipal;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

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

    public Page<AuditLogView> page(Long workspaceId, long page, long size, AuditAction action,
                                         AuditResourceType resourceType, String keyword) {
        if (workspaceId == null && !SecurityUtils.isAdmin()) {
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_REQUIRED);
        }
        if (workspaceId != null) {
            workspaceService.requireRead(workspaceId);
        }
        Pageable pageable = PageUtils.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        var result = auditLogRepository.findPage(workspaceId, action, resourceType,
                StringUtils.trimToNull(keyword), pageable);
        List<AuditLogView> records = result.getContent().stream().map(this::toView).collect(Collectors.toList());
        return new Page<>(records, result.getTotalElements());
    }

    private AuditLogView toView(AuditLogEntity audit) {
        return new AuditLogView(audit.getId(), audit.getWorkspaceId(), audit.getActorId(), audit.getActorName(),
                audit.getAction(), audit.getResourceType(), audit.getResourceId(), audit.getResourceName(),
                audit.getCreatedAt());
    }
}
