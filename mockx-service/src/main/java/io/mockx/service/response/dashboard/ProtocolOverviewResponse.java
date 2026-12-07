package io.mockx.service.response.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;


@Schema(description = "单个服务器的协议维度概览")
@Data
@AllArgsConstructor
public class ProtocolOverviewResponse {

    @Schema(description = "协议名称，取值 HTTP/SNMP/DIAMETER/COAP/WEBSOCKET/SMPP/LDAP/RADIUS", example = "HTTP")
    private String protocol;

    @Schema(description = "该服务器已注册的端点数量")
    private int endpointCount;

    @Schema(description = "在线客户端连接数，当前版本未纳入统计，恒为 0")
    private int runningClientCount;

    @Schema(description = "订阅数量，当前版本未纳入统计，恒为 0")
    private int subscriptionCount;

    @Schema(description = "按协议路由关键字分组的端点数量，键为路由分组标识（如 HTTP 的请求方法、Diameter 的 command_code/application_id），值为该分组下的端点数")
    private Map<String, Long> routeGroups;
}
