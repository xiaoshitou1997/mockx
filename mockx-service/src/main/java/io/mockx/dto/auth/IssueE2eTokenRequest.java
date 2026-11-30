package io.mockx.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "e2e 专用令牌签发请求（仅 MOCKX_E2E_ENABLED=true 时提供）")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class IssueE2eTokenRequest {

    @Schema(description = "e2e 通道口令，与 MOCKX_E2E_PASSWORD 一致")
    @NotBlank(message = "{validation.e2e.password.notBlank}")
    private String password;

    @Schema(description = "目标用户名，必须是已存在的账号")
    @NotBlank(message = "{validation.e2e.username.notBlank}")
    private String username;
}