package io.mockx.service.entity;

import io.mockx.service.entity.enums.AuditEventEnum;
import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import io.mockx.service.entity.BaseEntity;

@Getter
@Setter
@Entity
@Table(name = "audit_logs", indexes = {
        @Index(name = "idx_audit_logs_workspace_id_created_at", columnList = "workspace_id,created_at"),
        @Index(name = "idx_audit_logs_resource_type_resource_id", columnList = "resource_type,resource_id")
})
public class AuditLogEntity extends BaseEntity {

    /** V27 起可空：公告等平台级审计事件无工作区上下文。 */
    @Column(name = "workspace_id")
    private Long workspaceId;

    @Column(name = "actor_id", nullable = false)
    private Long actorId;

    @Column(name = "actor_name", nullable = false, length = 64)
    private String actorName;

    /** 事件身份（V34 方案 E：action+resource_type 合并；一个事件=一类可审写操作=一个写端点）。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "event", nullable = false, length = 48)
    private AuditEventEnum event;

    @Column(name = "resource_id", nullable = false)
    private Long resourceId;

    @Column(name = "resource_name", nullable = false, length = 128)
    private String resourceName;
}
