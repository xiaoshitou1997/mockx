package io.mockx.entity;

import io.mockx.persistence.JsonMapConverter;
import lombok.Data;
import lombok.EqualsAndHashCode;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.util.Map;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "scenes")
public class SceneEntity extends BaseEntity {

    @Column(name = "endpoint_id", nullable = false)
    private Long endpointId;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private Integer priority = 0;
    @Convert(converter = JsonMapConverter.class)
    @Lob
    @Column(name = "`condition`")
    private Map<String, Object> condition;
    @Convert(converter = JsonMapConverter.class)
    @Lob
    @Column(name = "response_payload")
    private Map<String, Object> responsePayload;
}
