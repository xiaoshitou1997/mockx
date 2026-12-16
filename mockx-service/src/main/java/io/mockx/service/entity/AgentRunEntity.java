package io.mockx.service.entity;

import io.mockx.service.entity.enums.AgentModeEnum;
import io.mockx.service.entity.enums.AgentRunStatusEnum;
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
import jakarta.persistence.Version;

import io.mockx.service.entity.BaseEntity;

@Getter
@Setter
@Entity
@SoftDelete(columnName = "deleted")
@Table(name = "agent_runs")
public class AgentRunEntity extends BaseEntity {


    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "server_id", nullable = false)
    private Long serverId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AgentRunStatusEnum status;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 16)
    private AgentModeEnum mode;

    @Column(name = "mock_plan_id")
    private Long mockPlanId;

    @Column(name = "completed_operations", nullable = false)
    private Integer completedOperations;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "summary")
    private String summary;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "error_message")
    private String errorMessage;

    @Version
    @Column(name = "version")
    private Long version;
}
