package io.mockx.service.entity;

import io.mockx.service.entity.enums.ResponseModeEnum;
import io.mockx.service.entity.JsonMapConverter;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SoftDelete;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.Map;
import io.mockx.service.entity.BaseEntity;


@Getter
@Setter
@Entity
@SoftDelete(columnName = "deleted")
@Table(name = "template_endpoints")
public class TemplateEndpointEntity extends BaseEntity {


    @Column(name = "template_id", nullable = false)
    private Long templateId;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "sort_order")
    private Integer sortOrder;

    @Convert(converter = JsonMapConverter.class)
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "route")
    private Map<String, Object> route;

    @Convert(converter = JsonMapConverter.class)
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "request_schema")
    private Map<String, Object> requestSchema;

    @Convert(converter = JsonMapConverter.class)
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "response_schema")
    private Map<String, Object> responseSchema;

    @Enumerated(EnumType.STRING)
    @Column(name = "response_mode", length = 16, nullable = false)
    private ResponseModeEnum responseMode = ResponseModeEnum.SCENE;

    @Column(name = "script_language", length = 64)
    private String scriptLanguage;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "script_content")
    private String scriptContent;
}
