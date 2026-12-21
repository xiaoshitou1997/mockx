package io.mockx.service.service;

import io.mockx.common.web.PageResp;
import io.mockx.common.util.PageUtils;
import io.mockx.service.response.audit.PageAuditLogItem;
import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.UserPrincipal;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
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

    /**
     * 管理域审计（M2）：公告等平台级事件无工作区上下文，workspace_id 落 NULL
     * （V27 起 audit_logs.workspace_id 可空）。
     */
    public void recordAdmin(AuditActionEnum action, AuditResourceTypeEnum resourceType,
                            Long resourceId, String resourceName) {
        record(null, action, resourceType, resourceId, resourceName);
    }

    /**
     * 自助注册审计（D2 批）：注册请求是匿名的（无 SecurityContext principal，record() 会
     * 抛 COMMON_UNAUTHORIZED），操作者语义上=新注册用户本人，显式传入。
     */
    public void recordRegister(Long workspaceId, Long userId, String username) {
        AuditLogEntity audit = new AuditLogEntity();
        audit.setWorkspaceId(workspaceId);
        audit.setActorId(userId);
        audit.setActorName(username);
        audit.setAction(AuditActionEnum.REGISTER);
        audit.setResourceType(AuditResourceTypeEnum.USER);
        audit.setResourceId(userId);
        audit.setResourceName(username);
        auditLogRepository.save(audit);
    }

    @Transactional(readOnly = true)
    public PageResp<PageAuditLogItem> page(Long workspaceId, long page, long size, AuditActionEnum action,
                                         AuditResourceTypeEnum resourceType, String keyword) {
        Asserts.isTrue(workspaceId != null, WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        if (workspaceId != null) {
            workspaceService.requireRead(workspaceId);
        }
        Pageable pageable = PageUtils.of(page, size,
                JpaSort.unsafe(Sort.Direction.DESC, "a.\"created_at\"", "a.\"id\""));
        var result = auditLogRepository.findPage(workspaceId,
                action == null ? null : action.name(),
                resourceType == null ? null : resourceType.name(),
                StringUtils.trimToNull(keyword), pageable);
        return PageResp.of(result, this::toResponse);
    }

    /**
     * 管理面跨工作区审计检索（M2 /admin-api/audit-logs/page）：不做归属校验，
     * 按 created_at 倒序；动作/操作人为关键字模糊匹配，时间范围为 [from, to)。
     */
    @Transactional(readOnly = true)
    public PageResp<PageAuditLogItem> pageAdmin(Long workspaceId, String actorUsername, String actionKeyword,
                                               Instant from, Instant to, long page, long size) {
        Pageable pageable = PageUtils.of(page, size,
                JpaSort.unsafe(Sort.Direction.DESC, "a.\"created_at\"", "a.\"id\""));
        var result = auditLogRepository.findAdminPage(workspaceId,
                StringUtils.trimToNull(actorUsername),
                StringUtils.trimToNull(actionKeyword),
                from == null ? null : from.atOffset(ZoneOffset.UTC),
                to == null ? null : to.atOffset(ZoneOffset.UTC),
                pageable);
        return PageResp.of(result, this::toResponse);
    }

    private PageAuditLogItem toResponse(AuditLogEntity audit) {
        return new PageAuditLogItem(audit.getId(), audit.getWorkspaceId(), audit.getActorId(), audit.getActorName(),
                audit.getAction(), audit.getResourceType(), audit.getResourceId(), audit.getResourceName(),
                audit.getCreatedAt());
    }
}
