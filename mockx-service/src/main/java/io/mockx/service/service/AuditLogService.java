package io.mockx.service.service;

import io.mockx.common.web.PageResp;
import io.mockx.common.util.PageUtils;
import io.mockx.service.response.audit.PageAuditLogItem;
import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.entity.WorkspaceEntity;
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
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;

import io.mockx.service.service.WorkspaceService;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final WorkspaceService workspaceService;
    private final WorkspaceRepository workspaceRepository;

    public AuditLogService(AuditLogRepository auditLogRepository, WorkspaceService workspaceService,
                           WorkspaceRepository workspaceRepository) {
        this.auditLogRepository = auditLogRepository;
        this.workspaceService = workspaceService;
        this.workspaceRepository = workspaceRepository;
    }

    /**
     * 自助注册审计（D2 批）：注册请求是匿名的（无 SecurityContext principal），操作者语义上=新注册用户本人，显式传入。
     * 通用写操作审计已由 AuditWriteFilter 全量兜底（2026-12-22 审计改造），手工 record/recordAdmin 通道退役。
     */
    public void recordRegister(Long workspaceId, Long userId, String username) {
        AuditLogEntity audit = new AuditLogEntity();
        audit.setWorkspaceId(workspaceId);
        audit.setActorId(userId);
        audit.setActorName(username);
        audit.setEvent(AuditEventEnum.USER_REGISTER);
        audit.setResourceId(userId);
        audit.setResourceName(username);
        auditLogRepository.save(audit);
    }

    @Transactional(readOnly = true)
    public PageResp<PageAuditLogItem> page(Long workspaceId, long page, long size, AuditEventEnum event, String keyword) {
        Asserts.isTrue(workspaceId != null, WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        if (workspaceId != null) {
            workspaceService.requireRead(workspaceId);
        }
        Pageable pageable = PageUtils.of(page, size,
                JpaSort.unsafe(Sort.Direction.DESC, "a.\"created_at\"", "a.\"id\""));
        var result = auditLogRepository.findPage(workspaceId,
                event == null ? null : event.name(),
                StringUtils.trimToNull(keyword), pageable);
        return PageResp.of(result, this::toResponse);
    }

    /**
     * 管理面跨工作区审计检索（M2 /admin-api/audit-logs/page）：不做归属校验，
     * 按 created_at 倒序；动作/操作人为关键字模糊匹配，时间范围为 [from, to)。
     */
    @Transactional(readOnly = true)
    public PageResp<PageAuditLogItem> pageAdmin(Long workspaceId, String actorUsername, String eventKeyword,
                                               Instant from, Instant to, long page, long size) {
        Pageable pageable = PageUtils.of(page, size,
                JpaSort.unsafe(Sort.Direction.DESC, "a.\"created_at\"", "a.\"id\""));
        var result = auditLogRepository.findAdminPage(workspaceId,
                StringUtils.trimToNull(actorUsername),
                StringUtils.trimToNull(eventKeyword),
                from == null ? null : from.atOffset(ZoneOffset.UTC),
                to == null ? null : to.atOffset(ZoneOffset.UTC),
                pageable);
        // 工作区名批量装配（表级设计 2026-12-23：审计行叙事「在哪个工作区」需可读名，#id 仅兜底）
        Map<Long, String> workspaceNames = loadWorkspaceNames(result.getContent());
        return PageResp.of(result, item -> toResponse(item, workspaceNames));
    }

    /** 审计保留期清理（UI-DESIGN V1.0 裁决 4）：日清任务调用，硬删 cutoff 前的过期行。 */
    @Transactional
    public int cleanupExpired(java.time.Instant cutoff) {
        return auditLogRepository.deleteExpiredBefore(cutoff.atOffset(java.time.ZoneOffset.UTC));
    }

    private PageAuditLogItem toResponse(AuditLogEntity audit) {
        return new PageAuditLogItem(audit.getId(), audit.getWorkspaceId(), audit.getActorId(), audit.getActorName(),
                audit.getEvent(), audit.getResourceId(), audit.getResourceName(),
                audit.getCreatedAt(), null);
    }

    private PageAuditLogItem toResponse(AuditLogEntity audit, Map<Long, String> workspaceNames) {
        PageAuditLogItem item = toResponse(audit);
        item.setWorkspaceName(audit.getWorkspaceId() == null ? null : workspaceNames.get(audit.getWorkspaceId()));
        return item;
    }

    private Map<Long, String> loadWorkspaceNames(List<AuditLogEntity> rows) {
        Set<Long> ids = rows.stream().map(AuditLogEntity::getWorkspaceId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) return Map.of();
        return workspaceRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(WorkspaceEntity::getId, WorkspaceEntity::getName));
    }
}
