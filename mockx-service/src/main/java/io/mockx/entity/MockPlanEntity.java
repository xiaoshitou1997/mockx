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
    // TextType 而非 @Lob：PostgreSQL 下 @Lob 映射为 oid，读取必须在事务内
    @Type(type = "org.hibernate.type.TextType")
    @Column(nullable = false)
    private String contentJson;
    @Type(type = "org.hibernate.type.TextType")
    @Column(name = "validation_result")
    private String validationResultJson;
}
