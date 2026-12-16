package io.mockx.service.request.endpoint;

import io.mockx.service.entity.enums.ResponseModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;


@Schema(description = "更新 Endpoint 的请求体，各字段整体覆盖原值")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateEndpointReq {
    @Schema(description = "Endpoint 名称，同一 Server 下不可重复，最长 128 字符", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "{validation.endpoint.name.notBlank}")
    @Size(max = 128, message = "{validation.endpoint.name.size}")
    private String name;
    @Schema(description = "路由匹配规则 JSON：HTTP/COAP 为 method+path，SNMP 为 pdu_type+oid，"
            + "DIAMETER 为 command_code+application_id，WEBSOCKET 为 path，SMPP 为 command_id，"
            + "LDAP 为 operation，RADIUS 为 code", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "{validation.endpoint.route.notNull}")
    private Map<String, Object> route;
    @Schema(description = "请求结构约束 JSON：HTTP 为 queryParams/headers/body.properties，"
            + "SNMP 为 values，DIAMETER 为 avps.properties，传空表示清除")
    private Map<String, Object> requestSchema;
    @Schema(description = "响应结构约束 JSON：HTTP 为 body.properties，SNMP 为 properties，"
            + "DIAMETER 为 avps.properties，传空表示清除")
    private Map<String, Object> responseSchema;
    @Schema(description = "响应模式：SCENE 按场景匹配返回，SCRIPT 执行脚本返回，默认 SCENE")
    private ResponseModeEnum responseMode = ResponseModeEnum.SCENE;
    @Schema(description = "脚本语言标识，responseMode 为 SCRIPT 时必填，最长 64 字符")
    @Size(max = 64, message = "{validation.endpoint.scriptLanguage.size}")
    private String scriptLanguage;
    @Schema(description = "脚本源码内容，responseMode 为 SCRIPT 时必填")
    private String scriptContent;
}
