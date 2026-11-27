package io.mockx.entity;

import io.mockx.enums.AgentRunOperationStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.Type;

import org.hibernate.annotations.JdbcTypeCode;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "agent_run_operations")
public class AgentRunOperationEntity extends BaseEntity {
    @Column(name = "agent_run_id", nullable = false)
    private Long agentRunId;
    @Column(nullable = false)
    private Integer sequence;
    @Column(nullable = false, length = 64)
    private String tool;
    @Column(name = "tool_call_id", length = 128)
    private String toolCallId;
    // TextType 而非 @Lob：PostgreSQL 下 @Lob 映射为 oid，读取必须在事务内
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(nullable = false)
    private String arguments;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AgentRunOperationStatus status;
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(nullable = false)
    private String result;
    @Column(name = "started_at")
    private LocalDateTime startedAt;
    @Column(name = "completed_at")
    private LocalDateTime completedAt;
    @Column(name = "error_code", length = 64)
    private String errorCode;
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "error_message")
    private String errorMessage;
}
