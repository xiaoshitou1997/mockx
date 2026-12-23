package io.mockx.service.entity;

import io.mockx.service.entity.enums.AuditEventEnum;
import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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
        @Index(name = "idx_audit_logs_actor_created", columnList = "actor_id,created_at"),
        @Index(name = "idx_audit_logs_event", columnList = "event")
})
public class AuditLogEntity extends BaseEntity {

    /** V27 起可空：公告等平台级审计事件无工作区上下文。 */

    @Column(name = "actor_id", nullable = false)
    private Long actorId;

    @Column(name = "actor_name", nullable = false, length = 64)
    private String actorName;

    /** 事件身份（V34 方案 E：action+resource_type 合并；一个事件=一类可审写操作=一个写端点）。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "event", nullable = false, length = 48)
    private AuditEventEnum event;

    /** 请求载荷快照（V35：对象形入参合并，脱敏+32KB 封顶；历史行为空）。 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "request_payload", columnDefinition = "jsonb")
    private String requestPayload;

    /** 响应载荷快照（V35：业务 data，脱敏后；历史行为空）。 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_payload", columnDefinition = "jsonb")
    private String responsePayload;
}
