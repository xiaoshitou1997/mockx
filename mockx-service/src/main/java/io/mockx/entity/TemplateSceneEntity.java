package io.mockx.entity;

import io.mockx.persistence.JsonMapConverter;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.Lob;
import javax.persistence.Table;
import java.util.Map;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "template_scenes")
public class TemplateSceneEntity extends BaseEntity {

    @Column(name = "template_endpoint_id", nullable = false)
    private Long templateEndpointId;

    @Column(nullable = false)
    private String name;

    @Column(name = "sort_order")
    private Integer sortOrder;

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
