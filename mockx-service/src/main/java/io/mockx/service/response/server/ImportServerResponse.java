package io.mockx.service.response.server;

import io.mockx.service.enums.ServerStatusEnum;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.ServerEnvironmentEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * 导入配置创建 Server 响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "导入配置创建 Server 响应载体")
@Data
@AllArgsConstructor
public class ImportServerResponse {
    @Schema(description = "Server 主键 ID")
    private Long id;
    @Schema(description = "Server 名称")
    private String name;
    @Schema(description = "Server 用途说明")
    private String description;
    @Schema(description = "所属环境：DEVELOPMENT/TEST/STAGING/PRODUCTION")
    private ServerEnvironmentEnum environment;
    @Schema(description = "标签列表")
    private List<String> tags;
    @Schema(description = "协议类型：HTTP/SNMP/DIAMETER/COAP/WEBSOCKET/SMPP/LDAP/RADIUS")
    private ProtocolEnum protocol;
    @Schema(description = "监听主机地址")
    private String host;
    @Schema(description = "监听端口")
    private Integer port;
    @Schema(description = "是否启用 TLS")
    private boolean tlsEnabled;
    @Schema(description = "是否已配置证书与私钥，证书内容本身不回显")
    private boolean certificateConfigured;
    @Schema(description = "运行状态：STOPPED/STARTING/RUNNING/ERROR")
    private ServerStatusEnum status;
    @Schema(description = "配置变更是否需要重启才生效")
    private boolean restartRequired;
    @Schema(description = "归属用户 ID")
    private Long userId;
    @Schema(description = "归属用户名")
    private String userName;
    @Schema(description = "创建时间")
    private Instant createdAt;

    public ImportServerResponse(ListServerResponseItem server) {
        this.id = server.getId();
        this.name = server.getName();
        this.description = server.getDescription();
        this.environment = server.getEnvironment();
        this.tags = server.getTags();
        this.protocol = server.getProtocol();
        this.host = server.getHost();
        this.port = server.getPort();
        this.tlsEnabled = server.isTlsEnabled();
        this.certificateConfigured = server.isCertificateConfigured();
        this.status = server.getStatus();
        this.restartRequired = server.isRestartRequired();
        this.userId = server.getUserId();
        this.userName = server.getUserName();
        this.createdAt = server.getCreatedAt();
    }
}
