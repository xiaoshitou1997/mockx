package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import io.mockx.service.response.template.EndpointTemplate;
import io.mockx.service.response.template.PanelTemplate;


@Schema(description = "Server 模板完整定义，用于导出、导入与实例化")
@Data
public class ServerTemplate {

    @Schema(description = "模板名称，最长 100 字符", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "{validation.template.name.notBlank}")
    @Size(max = 100, message = "{validation.template.name.size}")
    private String name;

    @Schema(description = "模板说明，最长 500 字符")
    @Size(max = 500, message = "{validation.template.description.size}")
    private String description;

    @Schema(description = "协议名称：HTTP/SNMP/DIAMETER/COAP/WEBSOCKET/SMPP/LDAP/RADIUS",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "{validation.template.protocol.notBlank}")
    private String protocol;

    @Schema(description = "模板分类，最长 50 字符")
    @Size(max = 50, message = "{validation.template.category.size}")
    private String category;

    @Schema(description = "模板版本号，最长 20 字符")
    @Size(max = 20, message = "{validation.template.version.size}")
    private String version;

    @Schema(description = "默认监听主机地址，最长 255 字符")
    @Size(max = 255, message = "{validation.template.host.size}")
    private String host;

    @Schema(description = "默认监听端口，实例化时可覆盖", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "{validation.template.port.notNull}")
    private Integer port;

    @Schema(description = "端点定义列表，实例化时逐个复制")
    @Valid
    private List<EndpointTemplate> endpoints = new ArrayList<>();

    @Schema(description = "管理面板声明列表，序列化为 JSON 存入 Server 配置")
    @Valid
    private List<PanelTemplate> panels = new ArrayList<>();
}
