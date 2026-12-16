package io.mockx.service.response.dashboard;

import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;


@Schema(description = "总览统计内部使用的请求日志投影行")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DashboardLog {

    @Schema(description = "请求日志 ID")
    private Long id;

    @Schema(description = "所属服务器 ID")
    private Long serverId;

    @Schema(description = "所属服务器名称")
    private String serverName;

    @Schema(description = "请求协议，取值 HTTP/SNMP/DIAMETER/COAP/WEBSOCKET/SMPP/LDAP/RADIUS")
    private ProtocolEnum protocol;

    @Schema(description = "请求状态，取值 MATCHED/ENDPOINT_MISS/SCENE_MISS/ERROR")
    private RequestLogStatusEnum status;

    @Schema(description = "请求处理耗时（毫秒），未记录时为空")
    private Long durationMs;

    @Schema(description = "请求记录时间")
    private Instant createdAt;
}
