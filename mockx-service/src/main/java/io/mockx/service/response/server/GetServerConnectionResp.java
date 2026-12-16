package io.mockx.service.response.server;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.service.entity.enums.ProtocolEnum;


@Schema(description = "Server 的连接信息与可直接使用的调用示例")
@Data
@AllArgsConstructor
public class GetServerConnectionResp {
    @Schema(description = "协议名称，取值为 ProtocolEnum 枚举名，如 HTTP、SNMP、DIAMETER")
    private String protocol;
    @Schema(description = "对外可访问的主机地址（内网地址已按公网入口改写）")
    private String host;
    @Schema(description = "Server 监听端口，1-65535")
    private Integer port;
    @Schema(description = "是否启用 TLS 加密")
    private boolean tlsEnabled;
    @Schema(description = "客户端调用示例文本，如 curl 命令或连接地址")
    private String example;
}
