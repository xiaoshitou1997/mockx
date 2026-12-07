package io.mockx.service.entity;

import io.mockx.service.persistence.JsonMapConverter;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SoftDelete;
import java.sql.Types;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Map;
import io.mockx.service.entity.BaseEntity;


@Getter
@Setter
@Entity
@SoftDelete(columnName = "deleted")
@Table(name = "scenes")
public class SceneEntity extends BaseEntity {


    @Column(name = "endpoint_id", nullable = false)
    private Long endpointId;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "priority", nullable = false)
    private Integer priority = 0;

    @Convert(converter = JsonMapConverter.class)
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "match_condition")
    private Map<String, Object> condition;

    @Convert(converter = JsonMapConverter.class)
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "response_payload")
    private Map<String, Object> responsePayload;
}
