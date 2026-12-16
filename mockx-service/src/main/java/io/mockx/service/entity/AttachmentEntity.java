package io.mockx.service.entity;

import io.mockx.service.entity.enums.AttachmentParseStatusEnum;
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

import io.mockx.service.entity.BaseEntity;

@Getter
@Setter
@Entity
@SoftDelete(columnName = "deleted")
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

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "object_key", nullable = false, length = 255)
    private String objectKey;

    @Column(name = "content_type", length = 255)
    private String contentType;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(name = "parse_status", nullable = false, length = 16)
    private AttachmentParseStatusEnum parseStatus = AttachmentParseStatusEnum.PENDING;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "parsed_text")
    private String parsedText;
}
