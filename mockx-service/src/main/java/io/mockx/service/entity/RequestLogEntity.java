package io.mockx.service.entity;

import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.JsonMapConverter;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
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
@Table(name = "request_logs")
public class RequestLogEntity extends BaseEntity {

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(name = "server_id", nullable = false)
    private Long serverId;

    @Column(name = "server_name", length = 128)
    private String serverName;

    /** 产生时所在工作区快照：服务器删除后日志仍归原工作区可见；不加 FK（工作区删除后孤儿保留）。 */
    @Column(name = "workspace_id")
    private Long workspaceId;

    @Column(name = "endpoint_id")
    private Long endpointId;

    @Column(name = "endpoint_name", length = 128)
    private String endpointName;

    @Column(name = "scene_id")
    private Long sceneId;

    @Column(name = "scene_name", length = 128)
    private String sceneName;

    @Enumerated(EnumType.STRING)
    @Column(name = "protocol", nullable = false, length = 16)
    private ProtocolEnum protocol;

    @Convert(converter = JsonMapConverter.class)
@JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "request_payload", nullable = false)
    private Map<String, Object> requestPayload;

    @Convert(converter = JsonMapConverter.class)
@JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "response_payload")
    private Map<String, Object> responsePayload;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private RequestLogStatusEnum status;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "duration_ms", nullable = false)
    private Long durationMs;
}
