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
import jakarta.validation.constraints.Size;
import java.util.List;


@Schema(description = "更新 Server 配置的请求体，未传字段保持原值")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateServerReq {
    @Schema(description = "Server 名称，同一工作区内不可重复，最长 128 字符", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "{validation.server.name.notBlank}")
    @Size(max = 128, message = "{validation.server.name.size}")
    private String name;
    @Schema(description = "Server 用途说明，传空值表示清除，最长 2000 字符")
    @Size(max = 2000, message = "{validation.server.description.size}")
    private String description;
    @Schema(description = "所属环境：DEVELOPMENT/TEST/STAGING/PRODUCTION")
    private ServerEnvironmentEnum environment;
    @Schema(description = "标签列表，整体覆盖原有标签，最多 32 个，单个最长 64 字符")
    @Size(max = 32, message = "{validation.server.tags.max}")
    private List<@Size(max = 64, message = "{validation.server.tag.size}") String> tags;
    @Schema(description = "协议类型，运行中修改会触发重启")
    private ProtocolEnum protocol;
    @Schema(description = "监听主机地址，运行中修改会触发重启，最长 255 字符")
    @Size(max = 255, message = "{validation.server.host.size}")
    private String host;
    @Schema(description = "监听端口，取值 1-65535，运行中修改会触发重启")
    @Min(value = 1, message = "{validation.server.port.min}")
    @Max(value = 65535, message = "{validation.server.port.max}")
    private Integer port;
    @Schema(description = "是否启用 TLS，为空表示不修改；启用时要求证书与私钥齐备")
    private Boolean tlsEnabled;
    @Schema(description = "PEM 格式证书内容，为空表示不修改")
    private String certPem;
    @Schema(description = "PEM 格式私钥内容，为空表示不修改")
    private String keyPem;
}
