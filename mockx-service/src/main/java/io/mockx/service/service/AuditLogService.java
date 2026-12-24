package io.mockx.service.service;

import io.mockx.common.web.PageResp;
import io.mockx.common.util.PageUtils;
import io.mockx.service.response.audit.AuditLogDetailResp;
import io.mockx.service.response.audit.PageAuditLogItem;
import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.exception.AuditErrorCodeEnum;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.service.security.SecurityUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * 自助注册审计：注册请求匿名（无 SecurityContext principal），操作者语义上=新注册用户本人，显式传入。
     */
    public void recordRegister(Long userId, String username) {
        AuditLogEntity audit = new AuditLogEntity();
        audit.setActorId(userId);
        audit.setActorName(username);
        audit.setEvent(AuditEventEnum.USER_REGISTER);
        auditLogRepository.save(audit);
    }

    /** 用户面审计=我的操作（V35 actor 界定）：只看自己；工作区维度由 workspace 自治，不在审计行上。 */
    @Transactional(readOnly = true)
    public PageResp<PageAuditLogItem> page(long page, long size, String eventKeyword, String keyword, Instant from, Instant to) {
        Pageable pageable = PageUtils.of(page, size,
                JpaSort.unsafe(Sort.Direction.DESC, "a.\"created_at\"", "a.\"id\""));
        var result = auditLogRepository.findPage(SecurityUtils.currentUserId(),
                AuditEventEnum.businessEventNames(),
                StringUtils.trimToNull(eventKeyword),
                StringUtils.trimToNull(keyword),
                from == null ? null : from.atOffset(ZoneOffset.UTC),
                to == null ? null : to.atOffset(ZoneOffset.UTC), pageable);
        return PageResp.of(result, this::toResponse);
    }

    /** 审计详情（V35）：载荷只随详情下发；非本人行一律 404。 */
    @Transactional(readOnly = true)
    public AuditLogDetailResp detail(Long id) {
        AuditLogEntity audit = Asserts.notNull(auditLogRepository.findById(id).orElse(null),
                AuditErrorCodeEnum.AUDIT_LOG_NOT_FOUND);
        Asserts.isTrue(audit.getActorId().equals(SecurityUtils.currentUserId()),
                AuditErrorCodeEnum.AUDIT_LOG_NOT_FOUND);
        return new AuditLogDetailResp(audit.getId(), audit.getActorId(), audit.getActorName(),
                audit.getEvent(), audit.getEvent().getCategory().name(), audit.getEvent().getResource().name(),
                audit.getCreatedAt(), audit.getRequestPayload(), audit.getResponsePayload());
    }

    /**
     * 管理面审计（/admin-api/audit-logs/page）：全平台，无工作区维度（管理面没有工作区概念，2026-12-23 裁决）。
     */
    @Transactional(readOnly = true)
    public PageResp<PageAuditLogItem> pageAdmin(String actorUsername, String eventKeyword,
                                               Instant from, Instant to, long page, long size) {
        Pageable pageable = PageUtils.of(page, size,
                JpaSort.unsafe(Sort.Direction.DESC, "a.\"created_at\"", "a.\"id\""));
        var result = auditLogRepository.findAdminPage(
                StringUtils.trimToNull(actorUsername),
                StringUtils.trimToNull(eventKeyword),
                from == null ? null : from.atOffset(ZoneOffset.UTC),
                to == null ? null : to.atOffset(ZoneOffset.UTC),
                pageable);
        return PageResp.of(result, this::toResponse);
    }

    /** 审计保留期清理（UI-DESIGN V1.0 裁决 4）：日清任务调用，硬删 cutoff 前的过期行。 */
    @Transactional
    public int cleanupExpired(java.time.Instant cutoff) {
        return auditLogRepository.deleteExpiredBefore(cutoff.atOffset(java.time.ZoneOffset.UTC));
    }

    private PageAuditLogItem toResponse(AuditLogEntity audit) {
        return new PageAuditLogItem(audit.getId(), audit.getActorId(), audit.getActorName(),
                audit.getEvent(), categoryOf(audit), resourceOf(audit), audit.getCreatedAt());
    }

    /** 动作分类派生字段：前端不再猜事件名前缀（L4 消费链闭环）。 */
    private String categoryOf(AuditLogEntity audit) {
        return audit.getEvent() == null ? null : audit.getEvent().getCategory().name();
    }

    /** 资源族派生字段：与 /api/dicts/audit_resource 的 value 同源。 */
    private String resourceOf(AuditLogEntity audit) {
        return audit.getEvent() == null ? null : audit.getEvent().getResource().name();
    }
}
