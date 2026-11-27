package io.mockx.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;
import io.mockx.enums.AttachmentParseStatus;
import org.hibernate.annotations.Type;

import org.hibernate.annotations.JdbcTypeCode;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "attachments")
public class AttachmentEntity extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "server_id", nullable = false)
    private Long serverId;
    @Column(name = "conversation_id")
    private Long conversationId;
    @Column(name = "message_id")
    private Long messageId;
    @Column(nullable = false)
    private String name;
    @Column(name = "object_key", nullable = false)
    private String objectKey;
    @Column(name = "content_type")
    private String contentType;
    @Column(name = "size_bytes")
    private Long sizeBytes;
    @Column(name = "parse_status", nullable = false, length = 32)
    @Enumerated(EnumType.STRING)
    private AttachmentParseStatus parseStatus = AttachmentParseStatus.PENDING;
    // TextType 而非 @Lob：PostgreSQL 下 @Lob 映射为 oid，读取必须在事务内
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "parsed_text")
    private String parsedText;
}
