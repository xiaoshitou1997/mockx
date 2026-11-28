package io.mockx.dto.template;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 模板实例化请求：workspaceId 缺失由 Controller 显式映射 40001（WORKSPACE_REQUIRED）。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InstantiateTemplateRequest {

    private Long workspaceId;

    private String serverName;

    @Min(value = 1, message = "{validation.template.port.min}")
    @Max(value = 65535, message = "{validation.template.port.max}")
    private Integer port;
}
