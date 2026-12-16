package io.mockx.service.request.server;

import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ServerEnvironmentEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;


@Schema(description = "创建 Server 的请求体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CreateServerReq {
    @Schema(description = "Server 名称，同一工作区内不可重复，最长 128 字符", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "{validation.server.name.notBlank}")
    @Size(max = 128, message = "{validation.server.name.size}")
    private String name;
    @Schema(description = "Server 用途说明，可为空，最长 2000 字符")
    @Size(max = 2000, message = "{validation.server.description.size}")
    private String description;
    @Schema(description = "所属环境：DEVELOPMENT/TEST/STAGING/PRODUCTION")
    private ServerEnvironmentEnum environment;
    @Schema(description = "标签列表，用于列表筛选，最多 32 个，单个最长 64 字符，重复标签会被去重")
    @Size(max = 32, message = "{validation.server.tags.max}")
    private List<@Size(max = 64, message = "{validation.server.tag.size}") String> tags;
    @Schema(description = "协议类型：HTTP/SNMP/DIAMETER/COAP/WEBSOCKET/SMPP/LDAP/RADIUS",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "{validation.server.protocol.notNull}")
    private ProtocolEnum protocol;
    @Schema(description = "监听主机地址，留空则使用默认地址，最长 255 字符")
    @Size(max = 255, message = "{validation.server.host.size}")
    private String host;
    @Schema(description = "监听端口，取值 1-65535", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "{validation.server.port.notNull}")
    @Min(value = 1, message = "{validation.server.port.min}")
    @Max(value = 65535, message = "{validation.server.port.max}")
    private Integer port;
    @Schema(description = "是否启用 TLS，启用时必须同时提供证书与私钥")
    private boolean tlsEnabled;
    @Schema(description = "PEM 格式证书内容，仅写入不回显")
    private String certPem;
    @Schema(description = "PEM 格式私钥内容，仅写入不回显")
    private String keyPem;
}
