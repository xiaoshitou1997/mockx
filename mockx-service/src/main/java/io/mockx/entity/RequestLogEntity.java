package io.mockx.entity;

import io.mockx.enums.Protocol;
import io.mockx.persistence.JsonMapConverter;
import io.mockx.protocol.log.RequestLogStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.Type;

import org.hibernate.annotations.JdbcTypeCode;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.util.Map;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "request_logs")
public class RequestLogEntity extends BaseEntity {

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;
    @Column(name = "server_id", nullable = false)
    private Long serverId;
    @Column(name = "workspace_id")
    private Long workspaceId;
    @Column(name = "server_name")
    private String serverName;
    @Column(name = "endpoint_id")
    private Long endpointId;
    @Column(name = "endpoint_name")
    private String endpointName;
    @Column(name = "scene_id")
    private Long sceneId;
    @Column(name = "scene_name")
    private String sceneName;
    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private Protocol protocol;
    @Convert(converter = JsonMapConverter.class)
    @Lob
    @Column(name = "request_payload", nullable = false)
    private Map<String, Object> requestPayload;
    @Convert(converter = JsonMapConverter.class)
    @Lob
    @Column(name = "response_payload")
    private Map<String, Object> responsePayload;
    @Column(nullable = false, length = 32)
    @Enumerated(EnumType.STRING)
    private RequestLogStatus status;
    // 错误信息参与关键字搜索（builder.lower(errorMessage)）：PostgreSQL 下 @Lob 会映射为 oid。
    // TextType 走 LONGVARCHAR：MySQL=longtext、PostgreSQL=text、H2 兼容。
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "error_message")
    private String errorMessage;
    @Column(name = "duration_ms", nullable = false)
    private Long durationMs;
}
