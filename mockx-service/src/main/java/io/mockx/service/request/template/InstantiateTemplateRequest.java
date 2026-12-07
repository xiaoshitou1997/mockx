package io.mockx.service.request.template;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "从模板实例化 Server 的请求体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InstantiateTemplateRequest {

    @Schema(description = "目标工作区 ID，缺失时返回工作区必填错误",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "{validation.template.workspaceId.notNull}")
    private Long workspaceId;

    @Schema(description = "新 Server 名称，最长 128 字符，留空则沿用模板名称")
    @Size(max = 128, message = "{validation.template.serverName.size.max}")
    private String serverName;

    @Schema(description = "新 Server 监听端口，取值 1-65535，留空则沿用模板端口")
    @Min(value = 1, message = "{validation.template.port.min}")
    @Max(value = 65535, message = "{validation.template.port.max}")
    private Integer port;
}
