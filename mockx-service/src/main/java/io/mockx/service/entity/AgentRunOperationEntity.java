package io.mockx.service.entity;

import io.mockx.service.entity.enums.AgentRunOperationStatusEnum;
import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SoftDelete;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;

import io.mockx.service.entity.BaseEntity;

@Getter
@Setter
@Entity
@SoftDelete(columnName = "deleted")
@Table(name = "agent_run_operations")
public class AgentRunOperationEntity extends BaseEntity {


    @Column(name = "agent_run_id", nullable = false)
    private Long agentRunId;

    @Column(name = "sequence", nullable = false)
    private Integer sequence;

    @Column(name = "tool", nullable = false, length = 64)
    private String tool;

    @Column(name = "tool_call_id", length = 128)
    private String toolCallId;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "arguments", nullable = false)
    private String arguments;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AgentRunOperationStatusEnum status;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "result", nullable = false)
    private String result;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "error_message")
    private String errorMessage;
}
