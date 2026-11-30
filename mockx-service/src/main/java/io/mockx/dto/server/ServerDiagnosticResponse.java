package io.mockx.dto.server;

import io.mockx.enums.DiagnosticAction;
import io.mockx.enums.DiagnosticSeverity;
import io.mockx.enums.ServerDiagnosticCode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "Server 健康诊断的单项结论")
@Data
@AllArgsConstructor
public class ServerDiagnosticResponse {
    @Schema(description = "诊断码：CONFIGURED_RUNNING_RUNTIME_STOPPED/CONFIGURED_STOPPED_RUNTIME_RUNNING/"
            + "CONFIGURED_ERROR/NO_ENDPOINTS/NO_SCENES/RESTART_REQUIRED")
    private ServerDiagnosticCode code;
    @Schema(description = "严重程度：INFO/WARNING/ERROR")
    private DiagnosticSeverity severity;
    @Schema(description = "建议操作：START/STOP/RESTART/ADD_ENDPOINT/ADD_SCENE/REVIEW_CONFIGURATION")
    private DiagnosticAction action;
}
