package io.mockx.entity;

import io.mockx.enums.AgentRunStatus;
import io.mockx.enums.AgentMode;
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
import jakarta.persistence.Version;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "agent_runs")
public class AgentRunEntity extends BaseEntity {
    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "server_id", nullable = false)
    private Long serverId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AgentRunStatus status;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AgentMode mode;
    @Column(name = "mock_plan_id")
    private Long mockPlanId;
    @Column(name = "completed_operations", nullable = false)
    private Integer completedOperations;
    // TextType 而非 @Lob：PostgreSQL 下 @Lob 映射为 oid，读取必须在事务内
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "summary")
    private String summary;
    @Column(name = "error_code", length = 64)
    private String errorCode;
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "error_message")
    private String errorMessage;
    @Version
    private Long version;
}
