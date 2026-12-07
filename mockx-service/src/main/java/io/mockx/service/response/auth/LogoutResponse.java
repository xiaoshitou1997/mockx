package io.mockx.service.response.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "退出登录响应载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LogoutResponse {

    @Schema(description = "OIDC 单点登出地址，未启用 OIDC 或会话无效时为空")
    private String oidcEndSessionUrl;
}
