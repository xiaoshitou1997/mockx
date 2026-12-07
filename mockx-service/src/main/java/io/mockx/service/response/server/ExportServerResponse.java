package io.mockx.service.response.server;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import io.mockx.service.response.server.EndpointExportResponse;

import io.mockx.service.response.server.ExportedServerConfig;

@Schema(description = "Server 完整配置导出与导入载体，含端点与场景定义")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ExportServerResponse {
    @Schema(description = "Server 基础配置")
    @NotNull(message = "{validation.server.export.server.notNull}")
    @Valid
    private ExportedServerConfig server;
    @Schema(description = "Server 下的端点及其场景列表")
    @Valid
    private List<EndpointExportResponse> endpoints;
}
