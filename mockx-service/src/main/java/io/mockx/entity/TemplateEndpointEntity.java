package io.mockx.entity;

import io.mockx.enums.ResponseMode;
import io.mockx.persistence.JsonMapConverter;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.Type;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Lob;
import javax.persistence.Table;
import java.util.Map;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "template_endpoints")
public class TemplateEndpointEntity extends BaseEntity {

    @Column(name = "template_id", nullable = false)
    private Long templateId;

    @Column(nullable = false)
    private String name;

    @Column(name = "sort_order")
    private Integer sortOrder;

    @Convert(converter = JsonMapConverter.class)
    @Lob
    @Column(name = "route")
    private Map<String, Object> route;

    @Convert(converter = JsonMapConverter.class)
    @Lob
    @Column(name = "request_schema")
    private Map<String, Object> requestSchema;

    @Convert(converter = JsonMapConverter.class)
    @Lob
    @Column(name = "response_schema")
    private Map<String, Object> responseSchema;

    @Enumerated(EnumType.STRING)
    @Column(name = "response_mode", length = 16, nullable = false)
    private ResponseMode responseMode = ResponseMode.SCENE;

    @Column(name = "script_language", length = 64)
    private String scriptLanguage;

    // TextType 而非 @Lob：PostgreSQL 下 @Lob 映射为 oid，读取必须在事务内
    @Type(type = "org.hibernate.type.TextType")
    @Column(name = "script_content")
    private String scriptContent;
}
