package io.mockx.service.response.server;

import io.mockx.service.entity.enums.RuntimeServerStatusEnum;
import io.mockx.service.entity.enums.ServerLimitationEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

import io.mockx.service.response.server.ServerDiagnostic;

@Schema(description = "Server 健康状态：配置态与运行态对比、统计与诊断建议")
@Data
@AllArgsConstructor
public class GetServerHealthResp {
    @Schema(description = "数据库记录的配置状态：STOPPED/STARTING/RUNNING/ERROR")
    private ServerStatusEnum configuredStatus;
    @Schema(description = "进程内实际运行状态：RUNNING/STOPPED")
    private RuntimeServerStatusEnum runtimeStatus;
    @Schema(description = "配置状态与运行状态是否一致")
    private boolean consistent;
    @Schema(description = "该 Server 下的端点数量")
    private long endpointCount;
    @Schema(description = "该 Server 下的场景数量")
    private long sceneCount;
    @Schema(description = "配置变更是否需要重启才生效")
    private boolean restartRequired;
    @Schema(description = "协议限制说明列表，如 COAP 端点变更需重启")
    private List<ServerLimitationEnum> limitations;
    @Schema(description = "诊断结论列表，无问题时为空")
    private List<ServerDiagnostic> diagnostics;
}
