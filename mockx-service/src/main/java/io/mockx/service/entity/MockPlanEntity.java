package io.mockx.service.entity;

import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SoftDelete;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import io.mockx.service.entity.BaseEntity;


@Getter
@Setter
@Entity
@Table(name = "mock_plans")
public class MockPlanEntity extends BaseEntity {


    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Column(name = "endpoint_id")
    private Long endpointId;

@JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "content_json", nullable = false)
    private String contentJson;

@JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "validation_result")
    private String validationResultJson;
}
