package io.mockx.service.response.endpoint;

import io.mockx.service.enums.ResponseModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;
import java.util.Map;

/**
 * 创建 Endpoint 响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "创建 Endpoint 响应载体")
@Data
@AllArgsConstructor
public class CreateEndpointResponse {
    @Schema(description = "Endpoint 主键 ID")
    private Long id;
    @Schema(description = "所属 Server 的 ID")
    private Long serverId;
    @Schema(description = "Endpoint 名称")
    private String name;
    @Schema(description = "路由匹配规则 JSON：HTTP/COAP 为 method+path，SNMP 为 pdu_type+oid，"
    + "DIAMETER 为 command_code+application_id，WEBSOCKET 为 path，SMPP 为 command_id，"
    + "LDAP 为 operation，RADIUS 为 code")
    private Map<String, Object> route;
    @Schema(description = "请求结构约束 JSON：HTTP 为 queryParams/headers/body.properties，"
    + "SNMP 为 values，DIAMETER 为 avps.properties")
    private Map<String, Object> requestSchema;
    @Schema(description = "响应结构约束 JSON：HTTP 为 body.properties，SNMP 为 properties，"
    + "DIAMETER 为 avps.properties")
    private Map<String, Object> responseSchema;
    @Schema(description = "响应模式：SCENE 按场景匹配返回，SCRIPT 执行脚本返回")
    private ResponseModeEnum responseMode;
    @Schema(description = "脚本语言标识")
    private String scriptLanguage;
    @Schema(description = "脚本源码内容")
    private String scriptContent;
    @Schema(description = "创建时间")
    private Instant createdAt;

    public CreateEndpointResponse(ListEndpointResponseItem endpoint) {
        this.id = endpoint.getId();
        this.serverId = endpoint.getServerId();
        this.name = endpoint.getName();
        this.route = endpoint.getRoute();
        this.requestSchema = endpoint.getRequestSchema();
        this.responseSchema = endpoint.getResponseSchema();
        this.responseMode = endpoint.getResponseMode();
        this.scriptLanguage = endpoint.getScriptLanguage();
        this.scriptContent = endpoint.getScriptContent();
        this.createdAt = endpoint.getCreatedAt();
    }
}
