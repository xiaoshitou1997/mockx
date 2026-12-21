package io.mockx.service.response.admin;

import io.swagger.v3.oas.annotations.media.Schema;


@Schema(description = "系统设置视图（管理台）")
public record GetSettingsResp(

        @Schema(description = "开放自助注册")
        boolean registrationEnabled) {
}
