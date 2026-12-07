package io.mockx.service.request.server;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

import io.mockx.service.response.server.EndpointExportResponse;
import io.mockx.service.response.server.ExportedServerConfig;

@Schema(description = "导入配置创建 Server 请求载体，形态与导出文档一致（server + endpoints 字段）")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ImportServerRequest {
    @Schema(description = "Server 基础配置", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "{validation.server.export.server.notNull}")
    @Valid
    private ExportedServerConfig server;
    @Schema(description = "Server 下的端点及其场景列表")
    @Valid
    private List<EndpointExportResponse> endpoints;
}
