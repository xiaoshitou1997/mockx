package io.mockx.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.Type;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "conversation_messages")
public class ConversationMessageEntity extends BaseEntity {
    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "server_id", nullable = false)
    private Long serverId;
    @Column(nullable = false, length = 16)
    private String role;
    // TextType 而非 @Lob：PostgreSQL 下 @Lob 映射为 oid，读取必须在事务内（聊天链路为长耗时调用）
    @Type(type = "org.hibernate.type.TextType")
    @Column(nullable = false)
    private String content;
    @Column(name = "agent_run_id")
    private Long agentRunId;
}
