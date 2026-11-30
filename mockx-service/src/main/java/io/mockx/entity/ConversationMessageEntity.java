package io.mockx.entity;

import io.mockx.enums.MessageRole;
import io.mockx.persistence.MessageRoleConverter;
import jakarta.persistence.Convert;

import lombok.Data;
import lombok.EqualsAndHashCode;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SoftDelete;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@SoftDelete(columnName = "deleted")
@Table(name = "conversation_messages")
public class ConversationMessageEntity extends BaseEntity {


    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "server_id", nullable = false)
    private Long serverId;

    @Convert(converter = MessageRoleConverter.class)
    @Column(name = "role", nullable = false, length = 16)
    private MessageRole role;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "content", nullable = false)
    private String content;

    @Column(name = "agent_run_id")
    private Long agentRunId;
}
