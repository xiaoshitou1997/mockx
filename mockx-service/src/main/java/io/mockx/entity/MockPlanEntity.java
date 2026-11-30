package io.mockx.entity;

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
@Table(name = "mock_plans")
public class MockPlanEntity extends BaseEntity {


    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "server_id", nullable = false)
    private Long serverId;

    @Column(name = "endpoint_id")
    private Long endpointId;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "content_json", nullable = false)
    private String contentJson;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "validation_result")
    private String validationResultJson;
}
