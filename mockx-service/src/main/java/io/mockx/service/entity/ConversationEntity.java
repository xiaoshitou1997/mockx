package io.mockx.service.entity;

import io.mockx.service.entity.enums.ConversationStatusEnum;
import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SoftDelete;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Version;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import io.mockx.service.entity.BaseEntity;


@Getter
@Setter
@Entity
@SoftDelete(columnName = "deleted")
@Table(name = "conversations")
public class ConversationEntity extends BaseEntity {


    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "server_id", nullable = false)
    private Long serverId;

    @Column(name = "endpoint_id")
    private Long endpointId;

    @Column(name = "title", nullable = false, length = 128)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ConversationStatusEnum status = ConversationStatusEnum.ACTIVE;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "context_summary")
    private String contextSummary;

    @Column(name = "context_summary_through_message_id")
    private Long contextSummaryThroughMessageId;
    @Version
    @Column(name = "version")
    private Long version;
}
