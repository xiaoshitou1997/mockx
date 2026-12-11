package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.mockx.service.response.template.SceneTemplate;

@Schema(description = "模板中的单个 Endpoint 定义")
@Data
public class EndpointTemplate {
    @Schema(description = "Endpoint 名称，模板内不可重复，最长 128 字符")
    @Size(max = 128, message = "{validation.endpoint.name.size}")
    private String name;
    @Schema(description = "展示顺序，数值小的排在前面")
    private Integer sortOrder;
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
    private String responseMode;
    @Schema(description = "脚本语言标识，responseMode 为 SCRIPT 时生效，最长 64 字符")
    @Size(max = 64, message = "{validation.endpoint.scriptLanguage.size}")
    private String scriptLanguage;
    @Schema(description = "脚本源码内容，responseMode 为 SCRIPT 时生效")
    private String scriptContent;
    @Schema(description = "该端点下的场景定义列表，实例化时一并复制")
    @Valid
    private List<SceneTemplate> scenes = new ArrayList<>();
}
