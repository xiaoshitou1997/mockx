package io.mockx.service.response.server;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "管理总览中的 Server 摘要")
@Data
@AllArgsConstructor
public class ServerSummaryResponse {
    @Schema(description = "Server 主键 ID")
    private Long id;
    @Schema(description = "Server 名称")
    private String name;
    @Schema(description = "协议名称字符串")
    private String protocol;
    @Schema(description = "监听主机地址")
    private String host;
    @Schema(description = "监听端口")
    private Integer port;
    @Schema(description = "运行状态字符串：STOPPED/STARTING/RUNNING/ERROR")
    private String status;
    @Schema(description = "来源模板 ID，非模板实例化为空")
    private Long sourceTemplateId;
}
