package io.mockx.service.request.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotNull;


@Schema(description = "更新系统设置请求载体（管理台）")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateSettingsReq {

    @Schema(description = "开放自助注册")
    @NotNull(message = "{validation.settings.registrationEnabled.notNull}")
    private Boolean registrationEnabled;

    @Schema(description = "MCP 工具形态：fine_grained / delegate；null=保持不变")
    private String mcpToolSurface;
}
