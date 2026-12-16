package io.mockx.service.response.server;

import io.mockx.service.entity.enums.ServerEnvironmentEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

import io.mockx.service.response.template.PanelTemplate;

@Schema(description = "导出配置中的 Server 基础信息")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ExportedServerConfig {
    @Schema(description = "Server 名称，导入时同一工作区内不可重复")
    @NotBlank(message = "{validation.server.name.notBlank}")
    @Size(max = 128, message = "{validation.server.name.size}")
    private String name;
    @Schema(description = "Server 用途说明")
    private String description;
    @Schema(description = "所属环境：DEVELOPMENT/TEST/STAGING/PRODUCTION")
    private ServerEnvironmentEnum environment;
    @Schema(description = "标签列表")
    private List<String> tags;
    @Schema(description = "协议名称字符串：HTTP/SNMP/DIAMETER/COAP/WEBSOCKET/SMPP/LDAP/RADIUS")
    @NotBlank(message = "{validation.server.protocol.notNull}")
    private String protocol;
    @Schema(description = "监听主机地址")
    private String host;
    @Schema(description = "监听端口，取值 1-65535")
    private Integer port;
    @Schema(description = "是否启用 TLS")
    private Boolean tlsEnabled;
    @Schema(description = "管理面板配置 JSON 字符串，结构为 PanelTemplate 列表")
    private String panelsJson;
}
