package io.mockx.service.response.admin;

import io.swagger.v3.oas.annotations.media.Schema;


@Schema(description = "系统设置视图（管理台）")
public record GetSettingsResp(

        @Schema(description = "开放自助注册")
        boolean registrationEnabled,

        @Schema(description = "MCP 工具形态：fine_grained=通用 agent 自设计直调 CRUD；delegate=一句话委托 generate_mock")
        String mcpToolSurface) {
}
