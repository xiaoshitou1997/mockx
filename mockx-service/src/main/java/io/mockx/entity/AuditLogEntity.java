package io.mockx.entity;

import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import lombok.Data;
import lombok.EqualsAndHashCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "audit_logs", indexes = {
        @Index(name = "idx_audit_workspace_created", columnList = "workspace_id,created_at"),
        @Index(name = "idx_audit_resource", columnList = "resource_type,resource_id")
})
public class AuditLogEntity extends BaseEntity {

    @Column(name = "workspace_id", nullable = false)
    private Long workspaceId;
    @Column(name = "actor_id", nullable = false)
    private Long actorId;
    @Column(name = "actor_name", nullable = false)
    private String actorName;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuditAction action;
    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false)
    private AuditResourceType resourceType;
    @Column(name = "resource_id", nullable = false)
    private Long resourceId;
    @Column(name = "resource_name", nullable = false)
    private String resourceName;
}
