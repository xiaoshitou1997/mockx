package io.mockx.service.response.server;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

import io.mockx.service.response.server.SceneExportResponse;

@Schema(description = "导出配置中的单个 Endpoint 定义")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EndpointExportResponse {
    @Schema(description = "Endpoint 名称，同一 Server 下不可重复")
    @NotBlank(message = "{validation.endpoint.name.notBlank}")
    @Size(max = 128, message = "{validation.endpoint.name.size}")
    private String name;
    @Schema(description = "路由匹配规则 JSON：HTTP/COAP 为 method+path，SNMP 为 pdu_type+oid，"
            + "DIAMETER 为 command_code+application_id，WEBSOCKET 为 path，SMPP 为 command_id，"
            + "LDAP 为 operation，RADIUS 为 code")
    @NotNull(message = "{validation.endpoint.route.notNull}")
    private Map<String, Object> route;
    @Schema(description = "请求结构约束 JSON：HTTP 为 queryParams/headers/body.properties，"
            + "SNMP 为 values，DIAMETER 为 avps.properties；用于校验请求字段与场景条件")
    private Map<String, Object> requestSchema;
    @Schema(description = "响应结构约束 JSON：HTTP 为 body.properties，SNMP 为 properties，"
            + "DIAMETER 为 avps.properties；用于校验场景响应报文")
    private Map<String, Object> responseSchema;
    @Schema(description = "响应模式：SCENE 按场景匹配返回，SCRIPT 执行脚本返回")
    private String responseMode;
    @Schema(description = "脚本语言标识，responseMode 为 SCRIPT 时生效")
    private String scriptLanguage;
    @Schema(description = "脚本源码内容，responseMode 为 SCRIPT 时生效")
    private String scriptContent;
    @Schema(description = "该 Endpoint 下的场景列表")
    @Valid
    private List<SceneExportResponse> scenes;
}
