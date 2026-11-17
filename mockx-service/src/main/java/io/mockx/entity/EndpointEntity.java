package io.mockx.entity;

import io.mockx.persistence.JsonMapConverter;
import io.mockx.enums.ResponseMode;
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
@Table(name = "endpoints")
public class EndpointEntity extends BaseEntity {

    @Column(name = "server_id", nullable = false)
    private Long serverId;
    @Column(nullable = false)
    private String name;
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
